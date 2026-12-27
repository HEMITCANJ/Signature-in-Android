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
    // Also accepts legacy hash-based names from pre-UUID versions, but never path separators.
    private val safeFileName = Regex("[A-Za-z0-9._-]{1,128}\\.p12")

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
        require(data.size >= 12 + 16) { "密钥文件已损坏或不完整" }
        val iv = data.copyOfRange(0, 12); cipher.init(Cipher.DECRYPT_MODE, storageKey(), javax.crypto.spec.GCMParameterSpec(128, iv)); return cipher.doFinal(data.copyOfRange(12, data.size))
    }

    fun save(alias: String, name: String, p12: ByteArray): SavedKey {
        val existing = list().firstOrNull { it.alias == alias }
        require(existing == null) { "别名已存在，请使用其他别名" }
        val file = "${java.util.UUID.randomUUID()}.p12"
        require(safeFileName.matches(file)) { "密钥文件名无效" }
        val target = java.io.File(dir, file)
        val temporary = java.io.File(dir, "$file.tmp-${java.util.UUID.randomUUID()}")
        try {
            java.io.FileOutputStream(temporary).use { stream ->
                stream.write(crypt(p12, true))
                stream.fd.sync()
            }
            require(temporary.renameTo(target)) { "无法保存密钥文件" }
        } finally {
            if (temporary.exists()) temporary.delete()
        }
        val all = prefs.getStringSet("items", emptySet()).orEmpty().filterNot { it.startsWith("$alias|") }.toMutableSet(); all.add("$alias|${name.replace('|', ' ')}|$file"); prefs.edit().putStringSet("items", all).apply()
        return SavedKey(alias, name, file)
    }

    fun list(): List<SavedKey> = prefs.getStringSet("items", emptySet()).orEmpty().mapNotNull { p ->
        runCatching { p.split('|').takeIf { it.size == 3 && it[0].isNotBlank() && it[2].isNotBlank() }?.let { SavedKey(it[0], it[1], it[2]) } }.getOrNull()
    }.sortedBy { it.alias }
    fun read(item: SavedKey): ByteArray {
        require(safeFileName.matches(item.fileName)) { "密钥文件名无效" }
        val root = dir.canonicalFile
        val file = java.io.File(root, item.fileName).canonicalFile
        require(file.parentFile == root) { "密钥文件路径无效" }
        require(file.isFile) { "密钥文件不存在" }
        return crypt(file.readBytes(), false)
    }

    fun delete(item: SavedKey) {
        require(safeFileName.matches(item.fileName)) { "密钥文件名无效" }
        val file = java.io.File(dir.canonicalFile, item.fileName).canonicalFile
        require(file.parentFile == dir.canonicalFile) { "密钥文件路径无效" }
        file.delete()
        prefs.edit().putStringSet("items", prefs.getStringSet("items", emptySet()).orEmpty().filterNot { it.startsWith("${item.alias}|") }.toSet()).apply()
    }

    fun import(alias: String, name: String, p12: ByteArray): SavedKey {
        require(alias.isNotBlank() && alias.length <= 120 && alias.none { it == '|' || it.isISOControl() }) { "导入别名不能为空、不能包含 | 或控制字符" }
        require(name.isNotBlank() && name.length <= 200 && name.none { it == '|' || it.isISOControl() }) { "证书名称无效" }
        require(p12.isNotEmpty() && p12.size <= 10 * 1024 * 1024) { "密钥库文件大小无效" }
        return save(alias, name, p12)
    }
}
