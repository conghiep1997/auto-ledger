package com.hipeteam.autoledger.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Background capture needs the key without an interactive authentication prompt. */
internal object DatabaseSecret {
    private const val ALIAS = "autoledger.database.wrap.v1"
    @Synchronized fun load(context: Context,name: String,existingDatabase: Boolean): ByteArray {
        val file = AtomicFile(File(context.noBackupFilesDir,"$name.key"))
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val hasFile = file.baseFile.exists() || File(file.baseFile.path + ".bak").exists()
        check(!existingDatabase || hasFile) { "Database key is missing; refusing to replace financial history" }
        check(!hasFile || store.containsAlias(ALIAS)) { "Database wrapping key is unavailable" }
        val key = if(store.containsAlias(ALIAS)) store.getKey(ALIAS,null) as SecretKey else {
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply {
                init(KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256).build())
            }.generateKey()
        }
        val aad = (context.packageName + ":" + name).toByteArray(Charsets.UTF_8)
        if(hasFile) {
            val bytes = file.readFully()
            check(bytes.size == 93 && bytes[0] == 1.toByte()) { "Invalid wrapped database key" }
            return Cipher.getInstance("AES/GCM/NoPadding").run {
                init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,bytes.copyOfRange(1,13)))
                updateAAD(aad); doFinal(bytes.copyOfRange(13,bytes.size))
            }.also { check(it.size == 64) }
        }
        val entropy = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val secret = entropy.joinToString("") { "%02x".format(it.toInt() and 255) }.toByteArray(Charsets.US_ASCII)
        entropy.fill(0)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE,key); updateAAD(aad) }
        val wrapped = byteArrayOf(1) + cipher.iv + cipher.doFinal(secret)
        val output = file.startWrite()
        try { output.write(wrapped); file.finishWrite(output) }
        catch(e: Exception) { file.failWrite(output); secret.fill(0); throw e }
        return secret
    }
}
