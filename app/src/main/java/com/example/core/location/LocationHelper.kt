package com.example.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.domain.model.Business
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class GeoPointData(
    val latitude: Double,
    val longitude: Double
) {
    fun isValid(): Boolean =
        !latitude.isNaN() &&
            !longitude.isNaN() &&
            latitude in -90.0..90.0 &&
            longitude in -180.0..180.0 &&
            !(latitude == 0.0 && longitude == 0.0)

    fun formattedCoordinates(): String =
        String.format(Locale.US, "%.5f, %.5f", latitude, longitude)

    fun toGoogleMapsPinUrl(): String =
        String.format(
            Locale.US,
            "https://www.google.com/maps/search/?api=1&query=%.6f,%.6f",
            latitude,
            longitude
        )
}

data class ReverseGeocodedAddress(
    val streetAddress: String?,
    val city: String?
)

object LocationHelper {

    private const val EARTH_RADIUS_KM = 6371.0

    // Exact pin inside full Google Maps place URLs: !3d22.5726!4d88.3639
    private val BANG_3D_4D_REGEX = Regex("""!3d(-?\d+(?:\.\d+)?)!4d(-?\d+(?:\.\d+)?)""")

    // Viewport/pin coordinates: @22.5726,88.3639
    private val AT_COORDS_REGEX = Regex("""@(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)""")

    // Query params: ?q=22.5726,88.3639 or &query=22.5726,88.3639 or ll= or destination= or center=
    private val QUERY_COORDS_REGEX = Regex(
        """(?:[?&](?:q|query|ll|center|destination)=|geo:)(-?\d+(?:\.\d+)?)[,\s]+(-?\d+(?:\.\d+)?)""",
        RegexOption.IGNORE_CASE
    )

    // Plain lat, lng anywhere in short text (e.g. "22.5726, 88.3639")
    private val PLAIN_COORDS_REGEX = Regex("""^\s*(-?\d{1,2}(?:\.\d+)?)\s*[,\s]\s*(-?\d{1,3}(?:\.\d+)?)\s*$""")

    // Extract any http/https URL pasted alongside text (e.g. Google Maps Share text)
    private val URL_EXTRACT_REGEX = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    /**
     * Parses coordinates from plain "lat, lng" strings or any standard Google Maps URL
     * without using any paid API.
     */
    fun parseGoogleMapsLocation(rawInput: String): GeoPointData? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        val decoded = runCatching { URLDecoder.decode(trimmed, "UTF-8") }.getOrDefault(trimmed)

        // 1. Prefer exact place pin (!3d...!4d...) over viewport (@lat,lng)
        extractPair(BANG_3D_4D_REGEX, decoded)?.let { return it }

        // 2. Query / geo URI coordinates
        extractPair(QUERY_COORDS_REGEX, decoded)?.let { return it }

        // 3. @lat,lng in Google Maps URL
        extractPair(AT_COORDS_REGEX, decoded)?.let { return it }

        // 4. Plain "22.5726, 88.3639"
        extractPair(PLAIN_COORDS_REGEX, decoded)?.let { return it }

        return null
    }

    private fun extractPair(regex: Regex, text: String): GeoPointData? {
        val match = regex.find(text) ?: return null
        val lat = match.groupValues.getOrNull(1)?.toDoubleOrNull() ?: return null
        val lng = match.groupValues.getOrNull(2)?.toDoubleOrNull() ?: return null
        val candidate = GeoPointData(lat, lng)
        return candidate.takeIf { it.isValid() }
    }

    /**
     * Resolves a pasted Google Maps link (including free short links like maps.app.goo.gl)
     * or plain coordinates into a GeoPointData. Uses zero paid APIs.
     */
    suspend fun resolveGoogleMapsInput(rawInput: String): Pair<GeoPointData, String>? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        // Direct parse first (instant, offline-capable)
        parseGoogleMapsLocation(trimmed)?.let { point ->
            val extractedUrl = URL_EXTRACT_REGEX.find(trimmed)?.value?.take(500)
                ?: point.toGoogleMapsPinUrl()
            return point to extractedUrl
        }

        // If it contains a short Google Maps URL (maps.app.goo.gl or goo.gl/maps), follow HTTP redirects
        val urlMatch = URL_EXTRACT_REGEX.find(trimmed)?.value ?: return null
        val lower = urlMatch.lowercase(Locale.US)
        val isShortMapsUrl = lower.contains("maps.app.goo.gl") ||
            lower.contains("goo.gl/maps") ||
            lower.contains("g.co/") ||
            lower.contains("google.com/maps") ||
            lower.contains("maps.google.")

        if (!isShortMapsUrl) return null

        val expandedUrl = withContext(Dispatchers.IO) {
            expandRedirectUrl(urlMatch)
        } ?: return null

        val parsed = parseGoogleMapsLocation(expandedUrl) ?: return null
        return parsed to urlMatch.take(500)
    }

    private fun expandRedirectUrl(startUrl: String, maxHops: Int = 5): String? {
        var current = startUrl
        repeat(maxHops) {
            var connection: HttpURLConnection? = null
            try {
                val url = URL(current)
                val protocol = url.protocol.lowercase(Locale.US)
                if (protocol != "https" && protocol != "http") return current
                connection = (url.openConnection() as? HttpURLConnection) ?: return current
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 5000
                connection.readTimeout = 5000
                connection.requestMethod = "GET"
                connection.setRequestProperty("User-Agent", "QueueLess-Android")
                val code = connection.responseCode
                val locationHeader = connection.getHeaderField("Location")
                if (code in 300..399 && !locationHeader.isNullOrBlank()) {
                    current = URL(url, locationHeader).toString()
                    if (parseGoogleMapsLocation(current) != null) {
                        return current
                    }
                } else {
                    return current
                }
            } catch (_: Exception) {
                return current
            } finally {
                connection?.disconnect()
            }
        }
        return current
    }

    /**
     * Free Android built-in Geocoder lookup from a street address / city query.
     */
    suspend fun geocodeAddress(context: Context, query: String): GeoPointData? {
        val clean = query.trim()
        if (clean.length < 3 || !Geocoder.isPresent()) return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val geocoder = Geocoder(context, Locale.getDefault())
                val address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    suspendCancellableCoroutine<Address?> { cont ->
                        geocoder.getFromLocationName(clean, 1) { results ->
                            if (cont.isActive) cont.resume(results.firstOrNull())
                        }
                    }
                } else {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocationName(clean, 1)?.firstOrNull()
                }
                address?.let {
                    GeoPointData(it.latitude, it.longitude).takeIf { p -> p.isValid() }
                }
            }.getOrNull()
        }
    }

    /**
     * Free Android built-in reverse Geocoder to auto-fill address and city from GPS coordinates.
     */
    suspend fun reverseGeocode(
        context: Context,
        latitude: Double,
        longitude: Double
    ): ReverseGeocodedAddress? {
        if (!Geocoder.isPresent()) return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val geocoder = Geocoder(context, Locale.getDefault())
                val address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    suspendCancellableCoroutine<Address?> { cont ->
                        geocoder.getFromLocation(latitude, longitude, 1) { results ->
                            if (cont.isActive) cont.resume(results.firstOrNull())
                        }
                    }
                } else {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
                }
                address?.let { addr ->
                    val streetLine = addr.getAddressLine(0)?.trim()?.takeIf { it.isNotEmpty() }
                        ?: listOfNotNull(addr.featureName, addr.thoroughfare, addr.subLocality)
                            .joinToString(", ")
                            .takeIf { it.isNotBlank() }
                    val city = addr.locality?.trim()?.takeIf { it.isNotEmpty() }
                        ?: addr.subAdminArea?.trim()?.takeIf { it.isNotEmpty() }
                        ?: addr.adminArea?.trim()?.takeIf { it.isNotEmpty() }
                    ReverseGeocodedAddress(
                        streetAddress = streetLine?.take(240),
                        city = city?.take(80)
                    )
                }
            }.getOrNull()
        }
    }

    /**
     * Fetches the user's real device GPS/Network location using Android's free LocationManager.
     * Returns null if permission is not granted or no location fix is available.
     */
    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentDeviceLocation(
        context: Context,
        timeoutMs: Long = 7000L
    ): GeoPointData? {
        if (!hasLocationPermission(context)) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null

        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                manager.allProviders.contains(LocationManager.FUSED_PROVIDER)
            ) {
                add(LocationManager.FUSED_PROVIDER)
            }
            if (manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                add(LocationManager.GPS_PROVIDER)
            }
            if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                add(LocationManager.NETWORK_PROVIDER)
            }
        }

        // Check if we already have a very fresh (< 2 min) last known location
        val bestLastKnown = providers
            .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
            .maxByOrNull { it.time }

        val now = System.currentTimeMillis()
        if (bestLastKnown != null && (now - bestLastKnown.time) <= 120_000L) {
            GeoPointData(bestLastKnown.latitude, bestLastKnown.longitude)
                .takeIf { it.isValid() }
                ?.let { return it }
        }

        val activeProvider = providers.firstOrNull()
        val liveLocation = if (activeProvider != null) {
            withTimeoutOrNull(timeoutMs) {
                requestSingleLocation(context, manager, activeProvider)
            }
        } else {
            null
        }

        val chosen = liveLocation ?: bestLastKnown ?: return null
        return GeoPointData(chosen.latitude, chosen.longitude).takeIf { it.isValid() }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestSingleLocation(
        context: Context,
        manager: LocationManager,
        provider: String
    ): Location? = suspendCancellableCoroutine { cont ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            runCatching {
                manager.getCurrentLocation(
                    provider,
                    signal,
                    ContextCompat.getMainExecutor(context)
                ) { location ->
                    if (cont.isActive) cont.resume(location)
                }
            }.onFailure {
                if (cont.isActive) cont.resume(null)
            }
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (cont.isActive) cont.resume(location)
                }

                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = Unit
            }
            cont.invokeOnCancellation {
                runCatching { manager.removeUpdates(listener) }
            }
            runCatching {
                @Suppress("DEPRECATION")
                manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
            }.onFailure {
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    /**
     * Haversine distance in kilometers between two coordinates.
     */
    fun distanceKm(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(rLat1) * cos(rLat2) * sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_KM * c
    }

    fun distanceToBusinessKm(userLocation: GeoPointData?, business: Business): Double? {
        if (userLocation == null) return null
        val lat = business.latitude ?: return null
        val lng = business.longitude ?: return null
        if (!GeoPointData(lat, lng).isValid()) return null
        return distanceKm(userLocation.latitude, userLocation.longitude, lat, lng)
    }

    fun formatDistance(km: Double, isBengali: Boolean): String {
        return if (km < 1.0) {
            val meters = ((km * 1000.0) / 10.0).roundToInt().coerceAtLeast(1) * 10
            if (isBengali) "${toBengaliDigits(meters.toString())} মিটার দূরে"
            else "$meters m away"
        } else if (km < 10.0) {
            val formatted = String.format(Locale.US, "%.1f", km)
            if (isBengali) "${toBengaliDigits(formatted)} কিমি দূরে"
            else "$formatted km away"
        } else {
            val rounded = km.roundToInt().toString()
            if (isBengali) "${toBengaliDigits(rounded)} কিমি দূরে"
            else "$rounded km away"
        }
    }

    private fun toBengaliDigits(value: String): String {
        val map = mapOf(
            '0' to '০', '1' to '১', '2' to '২', '3' to '৩', '4' to '৪',
            '5' to '৫', '6' to '৬', '7' to '৭', '8' to '৮', '9' to '৯'
        )
        return buildString(value.length) {
            for (ch in value) append(map[ch] ?: ch)
        }
    }

    /**
     * Builds the 100% free Google Maps Universal Directions URL.
     * Google Maps automatically uses the customer's current location as the origin.
     */
    fun buildDirectionsUrl(business: Business): String {
        val destination = if (business.hasCoordinates()) {
            String.format(Locale.US, "%.6f,%.6f", business.latitude, business.longitude)
        } else {
            Uri.encode("${business.name}, ${business.address}, ${business.city}")
        }
        return "https://www.google.com/maps/dir/?api=1&destination=$destination&travelmode=driving"
    }

    /**
     * Launches Google Maps directly with turn-by-turn directions from the customer's current
     * location straight to the business. Falls back cleanly to the browser if Maps app is absent.
     * 100% free — uses Google Maps Universal URLs, NO API key!
     */
    fun openGoogleMapsDirections(context: Context, business: Business): Boolean {
        val url = buildDirectionsUrl(business)
        return launchGoogleMapsUri(context, Uri.parse(url))
    }

    /**
     * Opens Google Maps so a business owner can drop/verify their shop pin and copy the link
     * or coordinates back into QueueLess. 100% free, NO API key!
     */
    fun openGoogleMapsPinPicker(
        context: Context,
        latitude: Double? = null,
        longitude: Double? = null,
        searchQuery: String? = null
    ): Boolean {
        val uri = when {
            latitude != null && longitude != null && GeoPointData(latitude, longitude).isValid() -> {
                val latLng = String.format(Locale.US, "%.6f,%.6f", latitude, longitude)
                Uri.parse("https://www.google.com/maps/search/?api=1&query=$latLng")
            }
            !searchQuery.isNullOrBlank() -> {
                Uri.parse("https://www.google.com/maps/search/?api=1&query=${Uri.encode(searchQuery.trim())}")
            }
            else -> Uri.parse("https://www.google.com/maps")
        }
        return launchGoogleMapsUri(context, uri)
    }

    private fun launchGoogleMapsUri(context: Context, uri: Uri): Boolean {
        val mapsIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openedInMaps = runCatching {
            context.startActivity(mapsIntent)
            true
        }.getOrDefault(false)

        if (openedInMaps) return true

        val fallbackIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(fallbackIntent)
            true
        }.getOrDefault(false)
    }
}
