package com.example.data.cloud

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    LIST,
    GET,
    WRITE
}

fun buildFirestoreErrorJson(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): JSONObject {
    val currentUser = Firebase.auth.currentUser
    val providerArray = JSONArray().apply {
        currentUser?.providerData?.forEach { profile ->
            put(
                JSONObject().apply {
                    put("providerId", profile.providerId)
                    put("displayName", profile.displayName ?: "")
                    put("email", profile.email ?: "")
                }
            )
        }
    }
    val authInfo = JSONObject().apply {
        put("userId", currentUser?.uid ?: "")
        put("email", currentUser?.email ?: "")
        put("emailVerified", currentUser?.isEmailVerified ?: false)
        put("isAnonymous", currentUser?.isAnonymous ?: false)
        put("tenantId", currentUser?.tenantId ?: "")
        put("providerInfo", providerArray)
    }
    return JSONObject().apply {
        put("error", exception.message ?: exception.toString())
        put("operationType", operationType.name.lowercase())
        put("path", path ?: "")
        put("authInfo", authInfo)
    }
}

fun handleFirestoreError(
    exception: Exception,
    operationType: OperationType,
    path: String?
): Nothing {
    val errJson = buildFirestoreErrorJson(exception, operationType, path)
    Log.e("FirestoreError", errJson.toString())
    throw RuntimeException("Firestore Error: $errJson", exception)
}
