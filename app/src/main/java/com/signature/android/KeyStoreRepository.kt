package com.signature.android

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.ByteArrayOutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

data class SavedKey(val alias: String, val displayName: String, val fileName: String)

class KeyStoreRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("keys", Context.MODE_PRIVATE)
    private val keyAlias = "signature.android.storage"
    private val dir get() = context.getDir("keystores", Context.MODE_PRIVATE)

    private fun storageKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return gen.generateKey()
    }

    private fun crypt(data: ByteArray, encrypt: Boolean): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        if (encrypt) { cipher.init(Cipher.ENCRYPT_MODE, storageKey()); return cipher.iv + cipher.doFinal(data) }
        require(data.size >= 13) { "密钥文件已损坏或不完整" }
        val iv = data.copyOfRange(0, 12); cipher.init(Cipher.DECRYPT_MODE, storageKey(), javax.crypto.spec.GCMParameterSpec(128, iv)); return cipher.doFinal(data.copyOfRange(12, data.size))
    }

    fun save(alias: String, name: String, p12: ByteArray): SavedKey {
        val existing = list().firstOrNull { it.alias == alias }
        val file = existing?.fileName ?: "${java.util.UUID.randomUUID()}.p12"
        java.io.File(dir, file).writeBytes(crypt(p12, true))
        val all = prefs.getStringSet("items", emptySet()).orEmpty().filterNot { it.startsWith("$alias|") }.toMutableSet(); all.add("$alias|${name.replace('|', ' ')}|$file"); prefs.edit().putStringSet("items", all).apply()
        return SavedKey(alias, name, file)
    }

    fun list(): List<SavedKey> = prefs.getStringSet("items", emptySet()).orEmpty().mapNotNull { p ->
        runCatching { p.split('|').takeIf { it.size == 3 && it[0].isNotBlank() && it[2].isNotBlank() }?.let { SavedKey(it[0], it[1], it[2]) } }.getOrNull()
    }.sortedBy { it.alias }
    fun read(item: SavedKey): ByteArray = crypt(java.io.File(dir, item.fileName).readBytes(), false)

    fun import(alias: String, name: String, p12: ByteArray): SavedKey {
        require(alias.matches(Regex("[A-Za-z0-9._-]{1,40}"))) { "别名只能包含字母、数字、点、下划线和短横线" }
        require(name.isNotBlank()) { "证书名称不能为空" }
        return save(alias, name, p12)
    }
}
