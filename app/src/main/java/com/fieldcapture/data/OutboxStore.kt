package com.fieldcapture.data

import android.content.Context
import android.graphics.Bitmap
import android.util.AtomicFile
import com.fieldcapture.BuildConfig
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import kotlinx.serialization.json.Json

class OutboxStore(context: Context) {
    private val root = File(context.filesDir, "fieldcapture")
    private val pending = File(root, "pending")
    private val sent = File(root, "sent")
    private val evidenceDir = File(root, "evidence")
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    init {
        listOf(pending, sent, evidenceDir).forEach {
            check(it.exists() || it.mkdirs()) { "Could not create FieldCapture storage at ${it.absolutePath}" }
        }
    }

    fun newJob(): JobRecord =
        JobRecord(jobId = UUID.randomUUID().toString(), createdAt = Instant.now().toString())
            .also(::save)

    fun save(record: JobRecord) {
        check(record.jobId.matches(Regex("[a-fA-F0-9-]{36}"))) { "Invalid job id" }
        val target = File(pending, "${record.jobId}.json")
        val atomic = AtomicFile(target)
        var stream: FileOutputStream? = null
        try {
            stream = atomic.startWrite()
            stream.write(json.encodeToString(record).toByteArray(Charsets.UTF_8))
            stream.fd.sync()
            atomic.finishWrite(stream)
        } catch (error: Exception) {
            stream?.let(atomic::failWrite)
            throw error
        }
    }

    fun saveEvidence(bitmap: Bitmap): Evidence {
        val id = UUID.randomUUID().toString()
        val fileName = "$id.jpg"
        val target = File(evidenceDir, fileName)
        val bytes = ByteArrayOutputStream().use { output ->
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 86, output)) { "JPEG encoding failed" }
            output.toByteArray()
        }
        val atomic = AtomicFile(target)
        var stream: FileOutputStream? = null
        try {
            stream = atomic.startWrite()
            stream.write(bytes)
            stream.fd.sync()
            atomic.finishWrite(stream)
        } catch (error: Exception) {
            stream?.let(atomic::failWrite)
            throw error
        }
        return Evidence(
            id = id,
            fileName = fileName,
            sha256 = sha256(bytes),
            capturedAt = Instant.now().toString(),
            quality = QualityCheck(
                accepted = true,
                brightnessMean = 0.0,
                laplacianVariance = 0.0,
                edgeCoverage = 0.0,
                centerEdgeShare = 0.0,
                flags = emptyList(),
            ),
        )
    }

    fun updateEvidenceQuality(evidence: Evidence, quality: QualityCheck): Evidence =
        evidence.copy(quality = quality)

    fun evidenceFile(fileName: String): File {
        require(fileName.matches(Regex("[a-fA-F0-9-]{36}\\.jpg"))) { "Invalid evidence file name" }
        return File(evidenceDir, fileName)
    }

    fun pendingRecords(): List<JobRecord> =
        pending.listFiles { file -> file.extension == "json" }
            .orEmpty()
            .map { file -> json.decodeFromString<JobRecord>(file.readText(Charsets.UTF_8)) }
            .sortedBy(JobRecord::createdAt)

    fun evidenceBytes(fileName: String): ByteArray = evidenceFile(fileName).readBytes()

    fun markSent(jobId: String) {
        val source = File(pending, "$jobId.json")
        val destination = File(sent, source.name)
        check(source.renameTo(destination)) { "Could not move synced job $jobId to sent archive" }
    }

    fun pendingCount(): Int = pending.listFiles { file -> file.extension == "json" }?.size ?: 0

    fun syncUrl(): String = BuildConfig.SYNC_URL.trim().trimEnd('/')

    fun syncToken(): String = BuildConfig.SYNC_TOKEN

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
