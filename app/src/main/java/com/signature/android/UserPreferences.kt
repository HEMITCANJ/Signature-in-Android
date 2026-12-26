package com.signature.android

import android.content.Context
import android.net.Uri

data class UserPreferences(
    val dynamicColor: Boolean = true,
    val seedColor: Long = 0xFF6750A4L,
    val cardOpacity: Float = 0.92f,
    val backgroundBlur: Float = 0f,
    val background: String? = null,
    val storage: StorageMode = StorageMode.INTERNAL,
    val downloadTree: String? = null,
)

enum class StorageMode { INTERNAL, EXTERNAL, DOWNLOAD_APKS }

class PreferencesRepository(context: Context) {
    private val prefs = context.getSharedPreferences("personalization", Context.MODE_PRIVATE)
    fun read() = UserPreferences(
        dynamicColor = prefs.getBoolean("dynamic", true),
        seedColor = prefs.getLong("seed", 0xFF6750A4L),
        cardOpacity = prefs.getFloat("opacity", .92f).coerceIn(.35f, 1f),
        backgroundBlur = prefs.getFloat("backgroundBlur", 0f).coerceIn(0f, 32f),
        background = prefs.getString("background", null),
        storage = runCatching { StorageMode.valueOf(prefs.getString("storage", "INTERNAL")!!) }.getOrDefault(StorageMode.INTERNAL),
        downloadTree = prefs.getString("downloadTree", null),
    )
    fun setDynamic(value: Boolean) = prefs.edit().putBoolean("dynamic", value).apply()
    fun setSeed(value: Long) = prefs.edit().putLong("seed", value).apply()
    fun setOpacity(value: Float) = prefs.edit().putFloat("opacity", value.coerceIn(.35f, 1f)).apply()
    fun setBackgroundBlur(value: Float) = prefs.edit().putFloat("backgroundBlur", value.coerceIn(0f, 32f)).apply()
    fun setBackground(value: String?) = prefs.edit().putString("background", value).apply()
    fun setStorage(value: StorageMode) = prefs.edit().putString("storage", value.name).apply()
    fun setDownloadTree(value: String?) = prefs.edit().putString("downloadTree", value).apply()
}

fun resolveDownloadApks(context: Context, tree: Uri): androidx.documentfile.provider.DocumentFile {
    val root = androidx.documentfile.provider.DocumentFile.fromTreeUri(context, tree)
        ?: error("无法访问所选文件夹")
    require(root.canWrite()) { "所选文件夹不可写" }
    val apks = if (root.name?.equals("apks", true) == true) root else root.findFile("apks") ?: root.createDirectory("apks")
    return (apks ?: error("无法创建 apks 文件夹")).also { require(it.isDirectory && it.canWrite()) { "apks 不是可写目录" } }
}
