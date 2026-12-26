package com.signature.android

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignatureApp(context: Context) {
    val repo = remember { KeyStoreRepository(context) }; var keys by remember { mutableStateOf(repo.list()) }; var tab by remember { mutableIntStateOf(0) }; var showCreate by remember { mutableStateOf(false) }; var message by remember { mutableStateOf<String?>(null) }
    Scaffold(topBar = { TopAppBar(title = { Text("signature in Android") }, actions = { IconButton({ message = "signature in Android 0.0.1ab · GPL-3.0\n本软件按原样提供，不附带任何明示或默示担保。\n许可证文本见项目 LICENSE。" }) { Icon(Icons.Default.Security, null) } }) }, floatingActionButton = { if (tab == 0) FloatingActionButton({ showCreate = true }) { Icon(Icons.Default.Add, "创建密钥") } }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(12.dp)); SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) { val labels = listOf("密钥" to Icons.Default.Key, "签名 APK" to Icons.Default.Lock); labels.forEachIndexed { index, pair -> SegmentedButton(selected = tab == index, onClick = { tab = index }, shape = SegmentedButtonDefaults.itemShape(index, labels.size), icon = { Icon(pair.second, null) }, label = { Text(pair.first) }) } }; Spacer(Modifier.height(16.dp))
            if (tab == 0) KeyList(keys, { showCreate = true }, message?.let { { message = null } }) else SignPanel(context, keys, { message = it })
        }
    }
    if (showCreate) CreateKeyDialog({ showCreate = false }, { r -> kotlinx.coroutines.CoroutineScope(Dispatchers.Main).launch { try { val created = withContext(Dispatchers.IO) { SigningEngine.createKey(r, repo) }; keys = keys + created; showCreate = false; message = "密钥已安全保存" } catch (e: Exception) { message = e.message ?: "创建失败" } } })
    message?.let { AlertDialog(onDismissRequest = { message = null }, confirmButton = { Button({ message = null }) { Text("知道了") } }, title = { Text("提示") }, text = { Text(it) }) }
}

@Composable private fun KeyList(keys: List<SavedKey>, onAdd: () -> Unit, clear: (() -> Unit)?) { Text("签名密钥", style = MaterialTheme.typography.headlineSmall); Text("私钥保存在应用私有目录并由 Android Keystore 加密。", style = MaterialTheme.typography.bodyMedium); Spacer(Modifier.height(12.dp)); if (keys.isEmpty()) Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) { Column(Modifier.padding(20.dp)) { Text("还没有密钥", style = MaterialTheme.typography.titleMedium); Text("创建一个 RSA 2048 密钥后即可签名 APK。") } } else keys.forEach { k -> Card(Modifier.fillMaxWidth().padding(bottom = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) { Column(Modifier.padding(16.dp)) { Text(k.displayName, style = MaterialTheme.typography.titleMedium); Text("别名：${k.alias}"); Text("PKCS#12 · RSA 2048", color = MaterialTheme.colorScheme.onSurfaceVariant) } } } }

@Composable private fun CreateKeyDialog(onCancel: () -> Unit, onCreate: (KeyRequest) -> Unit) { var alias by remember { mutableStateOf("") }; var name by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }; var days by remember { mutableStateOf("3650") }; AlertDialog(onDismissRequest = onCancel, title = { Text("创建签名密钥") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedTextField(alias, { alias = it }, label = { Text("别名") }, singleLine = true); OutlinedTextField(name, { name = it }, label = { Text("证书名称") }, singleLine = true); OutlinedTextField(password, { password = it }, label = { Text("密钥密码（至少 6 位）") }, visualTransformation = PasswordVisualTransformation(), singleLine = true); OutlinedTextField(days, { days = it.filter(Char::isDigit) }, label = { Text("有效期（天）") }, singleLine = true) } }, confirmButton = { Button({ onCreate(KeyRequest(alias.trim(), name.trim(), password.toCharArray(), days.toIntOrNull() ?: 3650)) }) { Text("创建") } }, dismissButton = { OutlinedButton(onCancel) { Text("取消") } }) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun SignPanel(context: Context, keys: List<SavedKey>, report: (String) -> Unit) { val scope = rememberCoroutineScope(); var apk by remember { mutableStateOf<Uri?>(null) }; var selected by remember { mutableStateOf<SavedKey?>(keys.firstOrNull()) }; var password by remember { mutableStateOf("") }; var outUri by remember { mutableStateOf<Uri?>(null) }; var idsigData by remember { mutableStateOf<ByteArray?>(null) }; var v1 by remember { mutableStateOf(true) }; var v2 by remember { mutableStateOf(true) }; var v3 by remember { mutableStateOf(true) }; var v4 by remember { mutableStateOf(false) }; var expanded by remember { mutableStateOf(false) }; val pickApk = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { apk = it }; val saveApk = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")) { uri -> outUri = uri }; val saveIdsig = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri -> if (uri != null && idsigData != null) scope.launch { try { withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(idsigData!!) } ?: error("无法写入 idsig") }; report("APK 与配套 idsig 均已保存") } catch (e: Exception) { report("idsig 保存失败：${e.message}") } } }
    Text("签名 APK", style = MaterialTheme.typography.headlineSmall); Text("使用你的证书为 APK 创建签名", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); Spacer(Modifier.height(16.dp)); OutlinedButton({ pickApk.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) { Text(apk?.let { displayName(context, it) } ?: "选择 .apk 文件") }; Spacer(Modifier.height(12.dp)); if (keys.isEmpty()) Text("请先在「密钥」页创建签名密钥。", color = MaterialTheme.colorScheme.error) else { androidx.compose.material3.ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) { OutlinedTextField(value = selected?.let { "${it.displayName} · ${it.alias}" } ?: "选择密钥", onValueChange = {}, readOnly = true, label = { Text("签名密钥") }, modifier = Modifier.menuAnchor().fillMaxWidth()); DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) { keys.forEach { key -> DropdownMenuItem(text = { Text("${key.displayName} · ${key.alias}") }, onClick = { selected = key; expanded = false }) } } } }; Spacer(Modifier.height(16.dp)); Text("签名方案", style = MaterialTheme.typography.titleMedium); listOf("v1（JAR）" to v1, "v2（APK）" to v2, "v3（APK）" to v3, "v4（增量 idsig）" to v4).forEach { (label, checked) -> Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(checked, { when (label[1]) { '1' -> v1 = it; '2' -> v2 = it; '3' -> v3 = it; else -> v4 = it }; if (label[1] == '4' && it) v2 = true }); Text(label) } }; if (v4) Text("v4 需要同时启用 v2，并会额外保存 .idsig 文件。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant); OutlinedTextField(password, { password = it }, label = { Text("密钥密码") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth()); Spacer(Modifier.height(12.dp)); Button({ if (apk == null || selected == null) report("请选择 APK 和密钥") else { idsigData = null; outUri = null; saveApk.launch("signed-${displayName(context, apk!!)}") } }, enabled = apk != null && selected != null, modifier = Modifier.fillMaxWidth()) { Text("选择输出位置") }; if (outUri != null) Button({ scope.launch { try { val output = withContext(Dispatchers.IO) { val input = File.createTempFile("input", ".apk", context.cacheDir); context.contentResolver.openInputStream(apk!!)?.use { source -> input.outputStream().use { dest -> source.copyTo(dest) } } ?: error("无法读取 APK"); val outputFile = File.createTempFile("signed", ".apk", context.cacheDir); SigningEngine.sign(input, outputFile, KeyStoreRepository(context).read(selected!!), selected!!.alias, password.toCharArray(), SignOptions(v1, v2, v3, v4)); context.contentResolver.openOutputStream(outUri!!)?.use { dest -> outputFile.inputStream().use { it.copyTo(dest) } } ?: error("无法保存签名 APK"); val idsig = File(outputFile.path + ".idsig"); val result = if (v4 && idsig.exists()) idsig.readBytes() else null; input.delete(); idsig.delete(); outputFile.delete(); result }; idsigData = output; if (v4 && output != null) saveIdsig.launch("signed-${displayName(context, apk!!)}.idsig") else report(if (v4) "APK 签名完成，但未生成 idsig。" else "签名完成，输出文件已保存") } catch (e: Exception) { report("签名失败：${e.message}") } } }, modifier = Modifier.fillMaxWidth()) { Text("开始签名") }
}

private fun displayName(context: Context, uri: Uri): String { val c = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null); c?.use { if (it.moveToFirst()) return it.getString(0) }; return DocumentFile.fromSingleUri(context, uri)?.name ?: "selected.apk" }
