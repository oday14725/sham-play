package com.example.xopvp.data.remote

import kotlinx.coroutines.Dispatchers
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class ShamApiException(val code: String, val httpStatus: Int) : IOException(code)

object ShamApi {
    const val BASE_URL = "https://sham-play-api.odayveo1.workers.dev"

    suspend fun get(path: String, token: String? = null): JSONObject =
        request("GET", path, null, token)

    suspend fun post(path: String, body: JSONObject = JSONObject(), token: String? = null): JSONObject =
        request("POST", path, body, token)

    suspend fun getBytes(path: String, token: String? = null): ByteArray =
        withContext(Dispatchers.IO) {
            val connection = (URL(BASE_URL + path).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                useCaches = false
                setRequestProperty("Accept", "image/jpeg")
                setRequestProperty("Cache-Control", "no-cache, no-store, max-age=0")
                setRequestProperty("Pragma", "no-cache")
                if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
            }
            try {
                val status = connection.responseCode
                if (status !in 200..299) {
                    val errorText = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                    val code = runCatching { JSONObject(errorText).optString("error") }.getOrNull()
                        .orEmpty().ifBlank { "server-error" }
                    throw ShamApiException(code, status)
                }
                val output = ByteArrayOutputStream()
                connection.inputStream.use { input ->
                    val buffer = ByteArray(4096)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > 64 * 1024) throw IOException("image-too-large")
                        output.write(buffer, 0, count)
                    }
                }
                output.toByteArray()
            } finally {
                connection.disconnect()
            }
        }

    private suspend fun request(
        method: String,
        path: String,
        body: JSONObject?,
        token: String?,
    ): JSONObject = withContext(Dispatchers.IO) {
        val connection = (URL(BASE_URL + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/json")
            if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
            if (body != null) doOutput = true
        }

        try {
            if (body != null) {
                connection.outputStream.use { stream ->
                    stream.write(body.toString().toByteArray(Charsets.UTF_8))
                }
            }

            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val response = if (responseText.isBlank()) JSONObject() else JSONObject(responseText)

            if (status !in 200..299) {
                val error = response.optString("error").ifBlank { "server-error" }
                throw ShamApiException(error, status)
            }
            response
        } finally {
            connection.disconnect()
        }
    }
}
