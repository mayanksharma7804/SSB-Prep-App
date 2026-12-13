package com.ssbprep.core.network

import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.auth.FirebaseAuth
import com.ssbprep.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/** A failed call to the SSB Prep server. [code] is the server's machine-readable error code. */
class ApiException(val code: String, message: String) : Exception(message)

/**
 * Client for the SSB Prep mini-server (a Cloudflare Worker, see server/worker).
 * Every request carries the Firebase ID token and an App Check token; the Worker verifies both
 * and never trusts anything else the app sends (prices, entitlements, payment state).
 */
@Singleton
class ApiClient @Inject constructor(
    private val auth: FirebaseAuth,
    private val json: Json,
) {
    val isConfigured: Boolean get() = BuildConfig.WORKER_URL.startsWith("https://")

    suspend fun post(path: String, body: JsonObject = JsonObject(emptyMap())): JsonObject {
        if (!isConfigured) throw ApiException("not-configured", "This service isn't available yet. Please try again later.")
        val user = auth.currentUser ?: throw ApiException("unauthenticated", "Please sign in again.")
        val idToken = user.getIdToken(false).await().token ?: throw ApiException("unauthenticated", "Please sign in again.")
        // Capped wait: copies not installed from Play can't get a Play Integrity token, and the server
        // decides whether one is required. Never let it stall a payment.
        val appCheck = kotlinx.coroutines.withTimeoutOrNull(3_000) {
            runCatching { FirebaseAppCheck.getInstance().getAppCheckToken(false).await().token }.getOrNull()
        }

        return withContext(Dispatchers.IO) {
            val conn = (URL(BuildConfig.WORKER_URL.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 30_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $idToken")
                appCheck?.let { setRequestProperty("X-Firebase-AppCheck", it) }
            }
            try {
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                val status = conn.responseCode
                val text = (if (status in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrDefault(JsonObject(emptyMap()))
                if (status !in 200..299) {
                    val code = obj["error"]?.jsonPrimitive?.content ?: "http-$status"
                    val message = obj["message"]?.jsonPrimitive?.content ?: "Something went wrong. Please try again."
                    throw ApiException(code, message)
                }
                obj
            } catch (e: IOException) {
                throw ApiException("network", "No internet connection. Please check your network.")
            } finally {
                conn.disconnect()
            }
        }
    }
}
