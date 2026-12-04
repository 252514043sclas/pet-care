package com.kavya.petcare.data.network

import android.content.Context
import android.os.Build
import android.util.Log
import com.kavya.petcare.data.session.SessionManager
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object NetworkConfig {
    private const val TAG = "PetCareNetwork"

    /**
     * TARGET ENVIRONMENTS:
     * - EMULATOR_XAMPP: "http://10.0.2.2/petcare/public/api/" (XAMPP Apache through QEMU emulator loopback)
     * - PHYSICAL_DEVICE_XAMPP: "http://172.23.176.206/petcare/public/api/" (XAMPP Apache via LAN IP)
     */
    const val EMULATOR_BASE_URL = "http://10.0.2.2/petcare/public/api/"
    const val LAN_BASE_URL = "http://172.23.176.206/petcare/public/api/"
    const val DEFAULT_BASE_URL = EMULATOR_BASE_URL

    /**
     * Detects whether the app is running on an Android Emulator or a Physical Device.
     */
    fun isEmulator(): Boolean {
        return (Build.FINGERPRINT.startsWith("generic")
                || Build.FINGERPRINT.startsWith("unknown")
                || Build.MODEL.contains("google_sdk")
                || Build.MODEL.contains("Emulator")
                || Build.MODEL.contains("Android SDK built for x86")
                || Build.MANUFACTURER.contains("Genymotion")
                || (Build.BRAND.startsWith("generic") && Build.DEVICE.startsWith("generic"))
                || "google_sdk" == Build.PRODUCT
                || Build.HARDWARE.contains("goldfish")
                || Build.HARDWARE.contains("ranchu"))
    }

    /**
     * Automatically resolves the reachable host URL:
     * - If running in an Emulator -> http://10.0.2.2/petcare/public/api/
     * - If running on a Physical Phone -> http://172.23.176.206/petcare/public/api/
     */
    fun getAutoDetectedBaseUrl(): String {
        val detected = if (isEmulator()) EMULATOR_BASE_URL else LAN_BASE_URL
        Log.d(TAG, "isEmulator=${isEmulator()}, autoDetectedBaseUrl=$detected")
        return detected
    }

    @Volatile
    private var apiService: PetCareApiService? = null

    @Volatile
    private var streamingClient: OkHttpClient? = null

    fun getApiService(context: Context): PetCareApiService {
        return apiService ?: synchronized(this) {
            apiService ?: buildRetrofit(context).create(PetCareApiService::class.java).also {
                apiService = it
            }
        }
    }

    /**
     * Unbuffered OkHttpClient for Server-Sent Events (SSE) chat, image, and video streaming.
     */
    fun getStreamingClient(context: Context): OkHttpClient {
        return streamingClient ?: synchronized(this) {
            streamingClient ?: buildOkHttpClient(context, includeBodyLogger = false, acceptSse = true).also {
                streamingClient = it
            }
        }
    }

    fun getCurrentBaseUrl(context: Context): String {
        val sessionManager = SessionManager.getInstance(context)
        return sessionManager.getBaseUrl() ?: getAutoDetectedBaseUrl()
    }

    private fun buildOkHttpClient(
        context: Context,
        includeBodyLogger: Boolean,
        acceptSse: Boolean = false
    ): OkHttpClient {
        val sessionManager = SessionManager.getInstance(context)

        val authInterceptor = Interceptor { chain ->
            val original = chain.request()
            val requestBuilder = original.newBuilder()
                .header("Accept", if (acceptSse) "text/event-stream" else "application/json")
                .header("Content-Type", "application/json")

            val token = sessionManager.getToken()
            if (!token.isNullOrBlank()) {
                requestBuilder.header("Authorization", "Bearer $token")
            }

            val response = chain.proceed(requestBuilder.build())
            if (response.code == 401 && !token.isNullOrBlank()) {
                val path = original.url.encodedPath
                if (!path.endsWith("auth/login") && !path.endsWith("auth/register")) {
                    Log.w(TAG, "Authenticated request returned 401 Unauthorized ($path). Invalidating session.")
                    sessionManager.clearSession()
                }
            }
            response
        }

        val builder = OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(240, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)

        if (includeBodyLogger) {
            val loggingInterceptor = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }
            builder.addInterceptor(loggingInterceptor)
        }

        return builder.build()
    }

    private fun buildRetrofit(context: Context): Retrofit {
        val baseUrl = getCurrentBaseUrl(context)
        Log.i(TAG, "Building Retrofit with Base URL: $baseUrl")

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(buildOkHttpClient(context, includeBodyLogger = true, acceptSse = false))
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    fun setCustomBaseUrl(context: Context, newUrl: String) {
        val sessionManager = SessionManager.getInstance(context)
        sessionManager.saveBaseUrl(newUrl)
        resetClient()
    }

    fun resetClient() {
        synchronized(this) {
            apiService = null
            streamingClient = null
        }
    }
}
