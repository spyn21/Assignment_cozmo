package com.fieldcapture.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
import kotlinx.serialization.encodeToString
import kotlinx.serialization.encodeToJsonElement
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class OutboxSyncWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {
    private val store = OutboxStore(context)
    private val json = Json { encodeDefaults = true }

    override suspend fun doWork(): Result {
        val baseUrl = store.syncUrl()
        if (baseUrl.isBlank()) return Result.success()
        return try {
            for (record in store.pendingRecords()) {
                val payload = buildJsonObject {
                    put("job", json.encodeToJsonElement(record))
                    put(
                        "evidence",
                        json.encodeToJsonElement(
                            record.evidence.map { item ->
                                buildJsonObject {
                                    put("id", item.id)
                                    put("fileName", item.fileName)
                                    put("mimeType", item.mimeType)
                                    put("sha256", item.sha256)
                                    put(
                                        "base64",
                                        Base64.getEncoder().encodeToString(store.evidenceBytes(item.fileName)),
                                    )
                                }
                            },
                        ),
                    )
                }.toString()
                post("$baseUrl/jobs", record.jobId, payload, store.syncToken())
                store.markSent(record.jobId)
            }
            Result.success()
        } catch (error: IOException) {
            Result.retry()
        }
    }

    private fun post(url: String, jobId: String, payload: String, token: String) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 8_000
            connection.readTimeout = 15_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Idempotency-Key", jobId)
            if (token.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer $token")
            connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            if (status !in 200..299) {
                val body = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (status >= 500 || status == 408 || status == 429) {
                    throw IOException("Temporary sync failure ($status)")
                }
                throw IllegalStateException("Sync rejected job $jobId ($status): $body")
            }
        } finally {
            connection.disconnect()
        }
    }
}
