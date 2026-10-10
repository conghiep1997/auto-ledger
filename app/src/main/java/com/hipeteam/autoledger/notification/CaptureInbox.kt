package com.hipeteam.autoledger.notification

import android.content.Context
import android.util.AtomicFile
import com.hipeteam.autoledger.security.DatabaseSecret
import com.hipeteam.autoledger.source.TransactionSource
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal class CorruptCaptureFile(cause: Exception? = null) : Exception("Invalid encrypted capture payload",cause)

/** Encrypted, bounded intake journal. Delete only after Room commits or sources are disabled. */
internal class CaptureInbox(private val context: Context,
    private val capacity: Int = 128, private val loadKey: (() -> javax.crypto.SecretKey)? = null) {
    private val directory = File(context.noBackupFilesDir, "capture-inbox")
    private val quarantineDirectory = File(context.noBackupFilesDir, "capture-quarantine")
    @Synchronized fun quarantined(): List<String> = quarantineDirectory.listFiles().orEmpty()
        .filter { it.name.endsWith(".event") }.map { it.name }.sorted()
    @Synchronized private fun quarantine(id: String) {
        // Keep ciphertext and its original AAD identity. Never delete financial evidence on decode failure.
        check(quarantined().size < 128) { "Encrypted quarantine is full" }
        check(quarantineDirectory.isDirectory || quarantineDirectory.mkdirs())
        check(File(directory,id).renameTo(File(quarantineDirectory,id))) { "Cannot quarantine capture file" }
    }
    private val key by lazy {
        loadKey?.invoke() ?: run {
            val secret = DatabaseSecret.load(context, "capture-inbox", pending().isNotEmpty() || quarantined().isNotEmpty())
            try { SecretKeySpec(java.security.MessageDigest.getInstance("SHA-256").digest(secret), "AES") }
            finally { secret.fill(0) }
        }
    }
    @Synchronized fun pending(): List<String> = directory.listFiles().orEmpty()
        .filter { it.name.endsWith(".event") || it.name.endsWith(".event.bak") }
        .map { it.name.removeSuffix(".bak") }.distinct().sorted()

    @Synchronized fun store(input: NotificationInput): String? {
        require(CapturePolicy.mayStore(input))
        val identity = com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint.raw(input)
        val pending = pending()
        pending.firstOrNull { it.contains("-$identity-") }?.let { return it }
        if (pending.size >= capacity) return null
        check(directory.isDirectory || directory.mkdirs())
        val json = JSONObject().apply {
            put("package", input.packageName); put("key", input.notificationKey)
            put("post", input.postTime); put("received", input.receivedAt.toEpochMilli())
            put("source", input.source.name); put("summary", input.groupSummary)
            put("title", input.title); put("text", input.text); put("big", input.bigText)
            put("sub", input.subText); put("group", input.groupKey)
            put("lines", JSONArray(input.textLines))
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
        // Keep a unique generation: an old replay must never acknowledge a new post-reset file.
        val id = "${System.currentTimeMillis()}-$identity-${UUID.randomUUID()}.event"
        cipher.updateAAD(id.toByteArray(Charsets.UTF_8))
        val data = byteArrayOf(1) + cipher.iv + cipher.doFinal(json.toString().toByteArray(Charsets.UTF_8))
        val file = AtomicFile(File(directory, id))
        val stream = file.startWrite()
        try { stream.write(data); file.finishWrite(stream) }
        catch (e: Exception) { file.failWrite(stream); throw e }
        return id
    }

    @Synchronized fun read(id: String): NotificationInput? {
        val file = AtomicFile(File(directory, id))
        if (!file.baseFile.exists() && !File(file.baseFile.path + ".bak").exists()) return null
        if(maxOf(file.baseFile.length(),File(file.baseFile.path + ".bak").length()) > 512 * 1024) {
            file.openRead().close() // AtomicFile restores a legacy backup before moving it.
            throw CorruptCaptureFile()
        }
        val data = file.readFully()
        if(data.size < 29 || data[0] != 1.toByte()) throw CorruptCaptureFile()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, data.copyOfRange(1,13)))
            updateAAD(id.toByteArray(Charsets.UTF_8))
        }
        val plaintext = cipher.doFinal(data.copyOfRange(13,data.size))
        try {
        val json = JSONObject(String(plaintext, Charsets.UTF_8))
        fun field(name: String): String? = if (json.isNull(name)) null else json.getString(name)
        return NotificationInput(json.getString("package"),json.getString("key"),json.getLong("post"),
            Instant.ofEpochMilli(json.getLong("received")),TransactionSource.valueOf(json.getString("source")),
            field("title"),field("text"),field("big"),field("sub"),
            json.getJSONArray("lines").let { lines -> List(lines.length()) { lines.getString(it) } },
            field("group"),json.getBoolean("summary"))
        } catch(e: org.json.JSONException) { throw CorruptCaptureFile(e) }
        catch(e: IllegalArgumentException) { throw CorruptCaptureFile(e) }
    }
    @Synchronized fun acknowledge(id: String) {
        val file = File(directory,id)
        AtomicFile(file).delete()
        check(!file.exists() && !File(file.path + ".bak").exists())
    }
    suspend fun replay(id: String, selected: Map<TransactionSource, String>,
        extended: List<com.hipeteam.autoledger.source.ExtendedSource>, epoch: Long,
        repository: com.hipeteam.autoledger.data.repository.NotificationRepository): Boolean =
        replay(id,epoch,repository) { CaptureSources(selected,extended) }

    suspend fun replay(id: String,epoch: Long,
        repository: com.hipeteam.autoledger.data.repository.NotificationRepository,
        sources: suspend () -> CaptureSources): Boolean {
        val input = try { read(id) ?: return false }
        catch(e: javax.crypto.AEADBadTagException) { quarantine(id); return false }
        catch(e: CorruptCaptureFile) { quarantine(id); return false }
        var source = sources().detect(input.packageName)
        // A disabled result may have been read while this source was being enabled.
        // Confirm it with a fresh settings read before deleting accepted evidence.
        if(source == null) source = sources().detect(input.packageName)
        val captured = source != null && repository.capture(input.copy(source = source), epoch) != null
        acknowledge(id)
        com.hipeteam.autoledger.diagnostics.CaptureDiagnostics.record(
            if(captured) com.hipeteam.autoledger.diagnostics.DiagnosticEvent.REPLAY_CAPTURED
            else com.hipeteam.autoledger.diagnostics.DiagnosticEvent.REPLAY_SKIPPED,
            input.packageName,source ?: input.source,
            reason = if(source == null) "SOURCE_NOT_ENABLED" else if(source != input.source) "SOURCE_REASSIGNED" else null)
        return captured
    }
    @Synchronized fun clear() {
        pending().forEach(::acknowledge)
        quarantined().forEach { check(File(quarantineDirectory,it).delete()) }
    }
}
