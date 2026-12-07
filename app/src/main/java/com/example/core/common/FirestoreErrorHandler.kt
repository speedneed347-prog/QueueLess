package com.example.core.common

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = try {
        FirebaseAuth.getInstance()
    } catch (_: Exception) {
        null
    }
    val currentUser = auth?.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

fun mapToUserFriendlyError(exception: Throwable): String {
    val causes = generateSequence(exception) { it.cause }
    val firestoreException = causes.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
    if (firestoreException != null) {
        return when (firestoreException.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Access denied. You do not have permission for this operation."
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Service temporarily unavailable. Check your internet connection and retry."
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                "Request timed out. Please retry when your connection stabilizes."
            FirebaseFirestoreException.Code.ABORTED ->
                "Queue state changed concurrently. Please try again."
            FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                "Your session has expired. Please sign in again."
            FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ->
                "Daily database quota reached. Please try again later."
            FirebaseFirestoreException.Code.NOT_FOUND ->
                "The requested record could not be found."
            else -> "Unable to complete the operation right now. Please try again."
        }
    }
    val msg = exception.message.orEmpty()
    return when {
        msg.contains("offline", ignoreCase = true) || msg.contains("network", ignoreCase = true) ->
            "You appear to be offline. Connect to the internet and try again."
        msg.contains("duplicate", ignoreCase = true) ->
            "You already have an active token for this service."
        msg.contains("closed", ignoreCase = true) ->
            "This queue is currently closed."
        msg.contains("paused", ignoreCase = true) ->
            "This queue is temporarily paused."
        msg.isNotBlank() && msg.length <= 160 && !msg.contains("Exception") -> msg
        else -> "Something went wrong. Please try again."
    }
}
