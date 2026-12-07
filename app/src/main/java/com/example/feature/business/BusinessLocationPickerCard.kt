package com.example.feature.business

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.StatusPill
import com.example.core.designsystem.StatusTone
import com.example.core.location.GeoPointData
import com.example.core.location.LocationHelper
import com.example.core.location.ReverseGeocodedAddress
import kotlinx.coroutines.launch

@Composable
fun BusinessLocationPickerCard(
    selectedLocation: GeoPointData?,
    googleMapsUrl: String?,
    addressQuery: String,
    isOnline: Boolean,
    onLocationSelected: (GeoPointData, String?) -> Unit,
    onReverseGeocoded: ((ReverseGeocodedAddress) -> Unit)? = null,
    onSaveClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mapsLinkInput by remember(googleMapsUrl) { mutableStateOf(googleMapsUrl.orEmpty()) }
    var isResolving by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    fun captureCurrentGps() {
        scope.launch {
            isResolving = true
            isError = false
            statusMessage = "Getting current GPS location..."
            val point = LocationHelper.fetchCurrentDeviceLocation(context)
            if (point != null) {
                val pinUrl = point.toGoogleMapsPinUrl()
                mapsLinkInput = pinUrl
                onLocationSelected(point, pinUrl)
                statusMessage = "GPS location captured (${point.formattedCoordinates()})."
                if (onReverseGeocoded != null) {
                    val resolvedAddr = LocationHelper.reverseGeocode(context, point.latitude, point.longitude)
                    if (resolvedAddr != null) {
                        onReverseGeocoded(resolvedAddr)
                    }
                }
            } else {
                isError = true
                statusMessage = "Could not get GPS fix. Make sure Location/GPS is turned on, or paste a Google Maps link below."
            }
            isResolving = false
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            captureCurrentGps()
        } else {
            isError = true
            statusMessage = "Location permission denied. You can still paste a Google Maps link below."
        }
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Google Maps Location",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (selectedLocation != null) {
                    StatusPill("Pin Set", StatusTone.OPEN)
                } else {
                    StatusPill("Optional", StatusTone.NEUTRAL)
                }
            }

            Text(
                text = "Pin your shop so nearby customers see you first and get one-tap Google Maps directions. 100% free — no Maps API needed.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilledTonalButton(
                    onClick = {
                        if (LocationHelper.hasLocationPermission(context)) {
                            captureCurrentGps()
                        } else {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    enabled = !isResolving,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("biz_use_gps_button")
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Use GPS", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = {
                        val opened = LocationHelper.openGoogleMapsPinPicker(
                            context = context,
                            latitude = selectedLocation?.latitude,
                            longitude = selectedLocation?.longitude,
                            searchQuery = addressQuery.takeIf { it.isNotBlank() }
                        )
                        if (opened) {
                            isError = false
                            statusMessage = "In Google Maps, long-press your shop -> tap Share -> Copy link, then paste it below."
                        } else {
                            isError = true
                            statusMessage = "No Maps app or browser found to open Google Maps."
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("biz_open_google_maps_button")
                ) {
                    Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open Maps", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            OutlinedTextField(
                value = mapsLinkInput,
                onValueChange = { mapsLinkInput = it },
                label = { Text("Paste Google Maps Link or Lat, Lng") },
                placeholder = { Text("https://maps.app.goo.gl/... or 22.5726, 88.3639") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("biz_maps_link_input")
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            isResolving = true
                            isError = false
                            statusMessage = "Reading Google Maps link..."
                            val resolved = LocationHelper.resolveGoogleMapsInput(mapsLinkInput)
                            if (resolved != null) {
                                onLocationSelected(resolved.first, resolved.second)
                                statusMessage = "Pin extracted: ${resolved.first.formattedCoordinates()}"
                            } else {
                                isError = true
                                statusMessage = "Could not find coordinates in that link. Copy a Google Maps Share link or enter lat, lng (e.g. 22.5726, 88.3639)."
                            }
                            isResolving = false
                        }
                    },
                    enabled = !isResolving && mapsLinkInput.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("biz_extract_maps_link_button")
                ) {
                    Text("Set from Link", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            isResolving = true
                            isError = false
                            statusMessage = "Locating address..."
                            val point = LocationHelper.geocodeAddress(context, addressQuery)
                            if (point != null) {
                                val pinUrl = point.toGoogleMapsPinUrl()
                                mapsLinkInput = pinUrl
                                onLocationSelected(point, pinUrl)
                                statusMessage = "Located address: ${point.formattedCoordinates()}"
                            } else {
                                isError = true
                                statusMessage = "Could not locate that address automatically. Use GPS or paste a Google Maps link."
                            }
                            isResolving = false
                        }
                    },
                    enabled = !isResolving && addressQuery.trim().length >= 3,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("biz_geocode_address_button")
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("From Address", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (isResolving) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(
                        text = statusMessage ?: "Resolving location...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }

            if (selectedLocation != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = "Saved Coordinates",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = selectedLocation.formattedCoordinates(),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                LocationHelper.openGoogleMapsPinPicker(
                                    context = context,
                                    latitude = selectedLocation.latitude,
                                    longitude = selectedLocation.longitude
                                )
                            },
                            modifier = Modifier.testTag("biz_verify_pin_button")
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Verify Pin")
                        }
                    }
                }
            }

            if (onSaveClick != null) {
                Button(
                    onClick = onSaveClick,
                    enabled = isOnline && selectedLocation != null && !isResolving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("biz_save_location_button")
                ) {
                    Text("Save Google Maps Location")
                }
            }
        }
    }
}
