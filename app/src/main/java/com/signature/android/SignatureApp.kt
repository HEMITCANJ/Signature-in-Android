@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.signature.android

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.blur
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.KeyStore

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignatureApp(context: Context, prefs: UserPreferences, onPrefsChanged: () -> Unit) {
    val keyRepo = remember { KeyStoreRepository(context) }
    val preferenceRepo = remember { PreferencesRepository(context) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var keys by remember { mutableStateOf(keyRepo.list()) }
    var tab by remember { mutableIntStateOf(0) }
    var showCreate by remember { mutableStateOf(false) }; var showImport by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var tasks by remember { mutableStateOf(emptyList<SigningTask>()) }
    val backgroundPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            preferenceRepo.setBackground(uri.toString()); onPrefsChanged()
        }
    }

    Box(Modifier.fillMaxSize()) {
        prefs.background?.let { raw ->
            val bitmap = produceState<ImageBitmap?>(initialValue = null, key1 = raw) {
                value = withContext(Dispatchers.IO) {
                    runCatching { loadBackground(context, Uri.parse(raw)) }.getOrNull()
                }
            }
            bitmap.value?.let { Image(it, null, Modifier.fillMaxSize().blur(prefs.backgroundBlur.dp), contentScale = ContentScale.Crop, alpha = .22f) }
        }
        Scaffold(
            containerColor = Color.Transparent,
            topBar = { TopAppBar(title = { Text("signature in Android") }, colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent), actions = { IconButton({ message = "signature in Android 0.0.1ab · GPL-3.0\n本软件按原样提供，不附带任何明示或默示担保。" }) { Icon(Icons.Default.Shield, "关于") } }) },
            floatingActionButton = { if (tab == 0) FloatingActionButton({ showCreate = true }) { Icon(Icons.Default.Add, "创建密钥") } }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
                Spacer(Modifier.height(12.dp))
                val labels = listOf("密钥" to Icons.Default.Key, "签名 APK" to Icons.Default.Lock, "设置" to Icons.Default.Settings)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) { labels.forEachIndexed { index, item -> SegmentedButton(tab == index, { tab = index }, SegmentedButtonDefaults.itemShape(index, labels.size), icon = { Icon(item.second, null) }, label = { Text(item.first) }) } }
                Spacer(Modifier.height(16.dp))
                when (tab) {
                    0 -> KeyList(keys, prefs.cardOpacity, { showImport = true })
                    1 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SignPanel(context, keys, prefs, preferenceRepo, { message = it }) { changedTask ->
                            scope.launch { tasks = if (tasks.any { it.id == changedTask.id }) tasks.map { if (it.id == changedTask.id) changedTask else it } else tasks + changedTask }
                        }
                        TaskList(tasks, prefs.cardOpacity)
                    }
                    else -> SettingsPanel(context, prefs, preferenceRepo, onPrefsChanged, { backgroundPicker.launch(arrayOf("image/*")) })
                }
            }
        }
    }
    if (showCreate) CreateKeyDialog(onCancel = { showCreate = false }) { request ->
        scope.launch {
            try {
                val created = withContext(Dispatchers.IO) { SigningEngine.createKey(request, keyRepo) }
                keys = keyRepo.list(); showCreate = false
                val info = "alias=${created.alias}\nname=${request.name}\norganization=${request.organization}\ncountry=${request.country}\npassword=${String(request.password)}\nvalidityDays=${request.days}"
                clipboard.setText(AnnotatedString(info))
                message = "All key information has been copied, please keep it properly.\n已复制您的密钥的全部信息，请妥善保管。"
            } catch (e: Exception) { message = e.message ?: "创建失败" } finally { request.password.fill('\u0000') }
        }
    }
    if (showImport) ImportKeyDialog(context, keyRepo, { showImport = false }, { keys = keyRepo.list(); showImport = false; message = "密钥已导入" })
    message?.let { AlertDialog(onDismissRequest = { message = null }, title = { Text("提示") }, text = { Text(it) }, confirmButton = { Button({ message = null }) { Text("知道了") } }) }
}

@Composable private fun TaskList(tasks: List<SigningTask>, opacity: Float) {
    if (tasks.isEmpty()) return
    Text("任务列表", style = MaterialTheme.typography.titleMedium)
    tasks.takeLast(8).reversed().forEach { task ->
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = opacity))) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) { Row(verticalAlignment = Alignment.CenterVertically) { if (task.state == TaskState.RUNNING) PolygonLoadingIndicator(); Text(task.title, Modifier.padding(start = 8.dp)) }; Text("${(task.progress * 100).toInt()}%") }
                Text(task.error ?: task.stage, style = MaterialTheme.typography.bodySmall, color = if (task.state == TaskState.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                MorphingProgressBar(task.progress, task.state == TaskState.RUNNING)
            }
        }
    }
}

@Composable
private fun PolygonLoadingIndicator() {
    val transition = rememberInfiniteTransition(label = "polygon-loader")
    val rotation by transition.animateFloat(0f, 360f, infiniteRepeatable(tween(1200)), label = "polygon-rotation")
    val primary = MaterialTheme.colorScheme.primary
    Canvas(Modifier.padding(2.dp).height(20.dp).fillMaxWidth(.08f)) {
        val radius = size.minDimension / 2f
        val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
        val path = Path()
        repeat(6) { index ->
            val angle = Math.toRadians((rotation + index * 60f - 90f).toDouble())
            val point = androidx.compose.ui.geometry.Offset(center.x + radius * kotlin.math.cos(angle).toFloat(), center.y + radius * kotlin.math.sin(angle).toFloat())
            if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
        }
        path.close()
        drawPath(path, primary)
    }
}

@Composable
private fun MorphingProgressBar(progress: Float, running: Boolean) {
    val transition = rememberInfiniteTransition(label = "curve-line-progress")
    val curveAmount by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "curve-amount"
    )
    val primary = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(12.dp)) {
        val y = size.height / 2f
        val end = size.width * progress.coerceIn(0f, 1f)
        val amplitude = if (running) size.height * .9f * curveAmount else 0f
        val path = Path().apply {
            moveTo(0f, y)
            cubicTo(end * .28f, y - amplitude, end * .72f, y + amplitude, end, y)
        }
        drawPath(path, primary, style = androidx.compose.ui.graphics.drawscope.Stroke(size.height * .55f, cap = StrokeCap.Round))
    }
}

@Composable
private fun KeyList(keys: List<SavedKey>, opacity: Float, onImport: () -> Unit) {
    Text("签名密钥", style = MaterialTheme.typography.headlineSmall)
    Text("PKCS#12 私钥保存在应用私有目录，并由 Android Keystore 加密。", color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(12.dp)); OutlinedButton(onImport) { Text("导入 PKCS#12 / JKS 密钥") }
    if (keys.isEmpty()) Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = opacity))) {
        Column(Modifier.padding(20.dp)) { Text("还没有密钥", style = MaterialTheme.typography.titleMedium); Text("点击右下角 + 创建 RSA 2048 密钥。") }
    } else keys.forEach { key ->
        Card(Modifier.fillMaxWidth().padding(bottom = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = opacity))) {
            Column(Modifier.padding(16.dp)) { Text(key.displayName, style = MaterialTheme.typography.titleMedium); Text("别名：${key.alias}"); Text("PKCS#12 · RSA 2048", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun CreateKeyDialog(onCancel: () -> Unit, onCreate: (KeyRequest) -> Unit) {
    var alias by remember { mutableStateOf("") }; var name by remember { mutableStateOf("") }; var organization by remember { mutableStateOf("") }; var country by remember { mutableStateOf("CN") }; var password by remember { mutableStateOf("") }; var confirm by remember { mutableStateOf("") }; var days by remember { mutableStateOf("3650") }
    AlertDialog(onDismissRequest = onCancel, title = { Text("创建签名密钥") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(alias, { alias = it }, label = { Text("别名") }, singleLine = true)
            OutlinedTextField(name, { name = it }, label = { Text("证书名称") }, singleLine = true)
            OutlinedTextField(organization, { organization = it }, label = { Text("组织名") }, singleLine = true)
            OutlinedTextField(country, { country = it.take(2).uppercase() }, label = { Text("国家代码（2 位）") }, singleLine = true)
            OutlinedTextField(password, { password = it }, label = { Text("密钥密码（至少 6 位）") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
            OutlinedTextField(confirm, { confirm = it }, label = { Text("确认密钥密码") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, isError = confirm.isNotEmpty() && confirm != password)
            OutlinedTextField(days, { days = it.filter(Char::isDigit) }, label = { Text("有效期（天）") }, singleLine = true)
        } }, confirmButton = { Button(enabled = password == confirm && password.length >= 6, onClick = { onCreate(KeyRequest(alias.trim(), name.trim(), organization.trim(), country.trim(), password.toCharArray(), days.toIntOrNull() ?: 3650)) }) { Text("创建") } }, dismissButton = { OutlinedButton(onCancel) { Text("取消") } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportKeyDialog(context: Context, repository: KeyStoreRepository, onCancel: () -> Unit, onImported: () -> Unit) {
    var file by remember { mutableStateOf<Uri?>(null) }; var alias by remember { mutableStateOf("") }; var name by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }; var format by remember { mutableStateOf("PKCS12") }; var formatOpen by remember { mutableStateOf(false) }; var importError by remember { mutableStateOf<String?>(null) }; var importing by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file = it }
    val importScope = rememberCoroutineScope()
    AlertDialog(onDismissRequest = onCancel, title = { Text("导入 PKCS#12 / JKS 密钥") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ExposedDropdownMenuBox(formatOpen, { formatOpen = it }) {
            OutlinedTextField(format, {}, readOnly = true, label = { Text("密钥库类型") }, modifier = Modifier.menuAnchor().fillMaxWidth())
            DropdownMenu(formatOpen, { formatOpen = false }) { listOf("PKCS12" to "P12 / PFX", "JKS" to "Java KeyStore").forEach { (value, label) -> DropdownMenuItem(text = { Text(label) }, onClick = { format = value; formatOpen = false }) } }
        }
        OutlinedButton({ picker.launch(arrayOf("application/x-pkcs12", "application/vnd.sun.j2me.app-descriptor", "application/octet-stream")) }) { Text(file?.let { displayName(context, it) } ?: "选择密钥文件") }
        OutlinedTextField(alias, { alias = it }, label = { Text("别名（可留空，使用密钥库第一个私钥）") }, singleLine = true)
        OutlinedTextField(name, { name = it }, label = { Text("显示名称") }, singleLine = true)
        OutlinedTextField(password, { password = it }, label = { Text("密钥库密码") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
        importError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    } }, confirmButton = { Button(enabled = !importing && file != null && name.isNotBlank(), onClick = {
        importing = true
        importScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val passwordChars = password.toCharArray()
                    try {
                        val bytes = context.contentResolver.openInputStream(file!!)?.use { it.readBytes() } ?: kotlin.error("无法读取密钥文件")
                        val source = KeyStore.getInstance(format).apply { load(bytes.inputStream(), passwordChars) }
                        val sourceAlias = alias.trim().ifBlank {
                            java.util.Collections.list(source.aliases()).firstOrNull { entry ->
                                source.isKeyEntry(entry) && runCatching { source.getKey(entry, passwordChars) is java.security.PrivateKey }.getOrDefault(false)
                            } ?: kotlin.error("密钥库中没有私钥条目")
                        }
                        val privateKey = source.getKey(sourceAlias, passwordChars) as? java.security.PrivateKey ?: kotlin.error("选中的条目不是私钥")
                        val chain = source.getCertificateChain(sourceAlias) ?: kotlin.error("找不到证书链")
                    val targetAlias = importedAlias(sourceAlias)
                    require(targetAlias == sourceAlias || alias.trim().isBlank()) { "别名包含不支持的字符，请留空后自动转换" }
                    val converted = KeyStore.getInstance("PKCS12").apply { load(null, null); setKeyEntry(targetAlias, privateKey, passwordChars, chain) }
                    val out = java.io.ByteArrayOutputStream(); converted.store(out, passwordChars)
                    val encryptedInput = out.toByteArray()
                    try { repository.import(targetAlias, name.trim(), encryptedInput) } finally { encryptedInput.fill(0) }
                        Result.success(Unit)
                    } finally { passwordChars.fill('\u0000') }
                } catch (e: Exception) { Result.failure<Unit>(e) }
            }
            result.onSuccess { importing = false; onImported() }.onFailure { importing = false; importError = it.message ?: "导入失败" }
        }
    }) { Text(if (importing) "导入中…" else "导入") } }, dismissButton = { OutlinedButton(enabled = !importing, onClick = onCancel) { Text("取消") } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SignPanel(context: Context, keys: List<SavedKey>, prefs: UserPreferences, preferences: PreferencesRepository, report: (String) -> Unit, updateTask: (SigningTask) -> Unit) {
    val scope = rememberCoroutineScope()
    var apk by remember { mutableStateOf<Uri?>(null) }; var selected by remember(keys) { mutableStateOf(keys.firstOrNull()) }; var password by remember { mutableStateOf("") }; var signing by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }; var v1 by remember { mutableStateOf(true) }; var v2 by remember { mutableStateOf(true) }; var v3 by remember { mutableStateOf(true) }; var v4 by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { apk = it }
    Text("签名 APK", style = MaterialTheme.typography.headlineSmall)
    Text("使用本地证书签名；签名后应用身份会变为所选密钥。", color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(12.dp))
    OutlinedButton({ picker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) }, Modifier.fillMaxWidth()) { Text(apk?.let { displayName(context, it) } ?: "选择 .apk 文件") }
    Spacer(Modifier.height(10.dp))
    if (keys.isEmpty()) Text("请先创建签名密钥。", color = MaterialTheme.colorScheme.error) else ExposedDropdownMenuBox(expanded, { expanded = it }) {
        OutlinedTextField(selected?.let { "${it.displayName} · ${it.alias}" } ?: "选择密钥", {}, readOnly = true, label = { Text("签名密钥") }, modifier = Modifier.menuAnchor().fillMaxWidth())
        DropdownMenu(expanded, { expanded = false }) { keys.forEach { key -> DropdownMenuItem(text = { Text("${key.displayName} · ${key.alias}") }, onClick = { selected = key; expanded = false }) } }
    }
    Spacer(Modifier.height(12.dp)); Text("签名方案", style = MaterialTheme.typography.titleMedium)
    listOf("v1（JAR）" to 1, "v2（APK）" to 2, "v3（APK）" to 3, "v4（idsig）" to 4).forEach { (title, number) ->
        val checked = when (number) { 1 -> v1; 2 -> v2; 3 -> v3; else -> v4 }
        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(checked, { value -> when (number) { 1 -> v1 = value; 2 -> v2 = value; 3 -> v3 = value; else -> { v4 = value; if (value) v2 = true } } }); Text(title) }
    }
    OutlinedTextField(password, { password = it }, label = { Text("密钥密码") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(12.dp))
    Button(enabled = !signing && apk != null && selected != null, modifier = Modifier.fillMaxWidth(), onClick = {
        val source = apk ?: return@Button; val key = selected ?: return@Button
        val taskId = java.util.UUID.randomUUID().toString()
        val taskTitle = "签名：${displayName(context, source)}"
        val signingPassword = password.toCharArray()
        password = ""
        signing = true
        updateTask(SigningTask(taskId, taskTitle, TaskState.RUNNING, 0.02f, "准备中"))
        scope.launch {
            try {
                updateTask(SigningTask(taskId, taskTitle, TaskState.RUNNING, 0.12f, "读取 APK"))
                val destination = when (prefs.storage) {
                    StorageMode.INTERNAL -> null
                    StorageMode.EXTERNAL, StorageMode.DOWNLOAD_APKS -> preferences.read().downloadTree?.let(Uri::parse)
                }
                if (prefs.storage != StorageMode.INTERNAL && destination == null) error("请先到设置中授权输出文件夹")
                val savedPath = withContext(Dispatchers.IO) {
                    val input = File.createTempFile("source-", ".apk", context.cacheDir)
                    var output: File? = null
                    try {
                        context.contentResolver.openInputStream(source)?.use { from -> input.outputStream().use { to -> from.copyTo(to) } } ?: error("无法读取 APK")
                        output = File.createTempFile("signed-", ".apk", context.cacheDir)
                        val signedOutput = output ?: error("无法创建输出文件")
                        updateTask(SigningTask(taskId, taskTitle, TaskState.RUNNING, 0.42f, "生成签名"))
                        SigningEngine.sign(input, signedOutput, KeyStoreRepository(context).read(key), key.alias, signingPassword, SignOptions(v1, v2, v3, v4))
                        val baseName = signedOutputName(displayName(context, source))
                        val outputTree = if (prefs.storage == StorageMode.INTERNAL) null else if (prefs.storage == StorageMode.DOWNLOAD_APKS) {
                            resolveDownloadApks(context, destination!!)
                        } else {
                            DocumentFile.fromTreeUri(context, destination!!) ?: error("无法打开授权目录")
                        }
                        updateTask(SigningTask(taskId, taskTitle, TaskState.RUNNING, 0.82f, "写入输出文件"))
                        val apkUri = if (prefs.storage == StorageMode.INTERNAL) {
                            val target = File(context.filesDir, baseName); signedOutput.copyTo(target, overwrite = true); Uri.fromFile(target)
                        } else {
                            writeDocument(context, outputTree!!, baseName, "application/vnd.android.package-archive", signedOutput.inputStream())
                        }
                        val idsigFile = File(signedOutput.path + ".idsig")
                        if (v4 && !idsigFile.exists()) error("v4 签名未生成 .idsig 文件")
                        if (v4 && outputTree != null) writeDocument(context, outputTree, "$baseName.idsig", "application/octet-stream", idsigFile.inputStream())
                        else if (v4 && idsigFile.exists() && prefs.storage == StorageMode.INTERNAL) idsigFile.copyTo(File(context.filesDir, "$baseName.idsig"), overwrite = true)
                        apkUri.toString()
                    } finally { input.delete(); output?.let { File(it.path + ".idsig").delete(); it.delete() } }
                }
                updateTask(SigningTask(taskId, taskTitle, TaskState.SUCCESS, 1f, "完成"))
                report("签名完成：$savedPath" + if (v4) "（配套 .idsig 已保存）" else "")
            } catch (e: Exception) { updateTask(SigningTask(taskId, taskTitle, TaskState.FAILED, 1f, "失败", e.message)); report("签名失败：${e.message}") } finally { signingPassword.fill('\u0000'); signing = false }
        }
    }) { Text(if (signing) "签名中…" else "签名并保存") }
    Text(when (prefs.storage) { StorageMode.INTERNAL -> "保存到应用内部文件目录（其他应用不可直接浏览）"; StorageMode.EXTERNAL -> "保存到设置中授权的外部文件夹"; StorageMode.DOWNLOAD_APKS -> "保存到 Download/apks" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun writeDocument(context: Context, dir: DocumentFile, name: String, mime: String, source: java.io.InputStream): Uri {
    source.use { input ->
        require(dir.isDirectory && dir.canWrite()) { "输出目录不可写" }
        val safeName = name.replace('/', '_').replace('\\', '_')
        dir.findFile(safeName)?.delete()
        val file = dir.createFile(mime, safeName) ?: error("无法创建输出文件")
        context.contentResolver.openOutputStream(file.uri, "w")?.use { output -> input.copyTo(output) } ?: error("无法写入输出文件")
        return file.uri
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsPanel(context: Context, prefs: UserPreferences, repository: PreferencesRepository, changed: () -> Unit, chooseBackground: () -> Unit) {
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            repository.setDownloadTree(uri.toString()); changed()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("个性化", style = MaterialTheme.typography.headlineSmall)
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = prefs.cardOpacity))) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("外观", style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) { Text("莫奈动态取色"); Text("Android 12+ 跟随系统壁纸配色", style = MaterialTheme.typography.bodySmall) }
                    Switch(prefs.dynamicColor, { repository.setDynamic(it); changed() })
                }
                if (!prefs.dynamicColor) {
                    Text("自定义主题色")
                    val swatches = listOf(0xFF6750A4L, 0xFF006D3BL, 0xFF0061A4L, 0xFFBA1A1AL, 0xFF7D5260L, 0xFF805610L)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { swatches.forEach { color -> FilterChip(prefs.seedColor == color, { repository.setSeed(color); changed() }, label = { Text("●") }) } }
                    Text("点选色块即可应用；莫奈取色关闭时生效。", style = MaterialTheme.typography.bodySmall)
                }
                Text("卡片不透明度 ${(prefs.cardOpacity * 100).toInt()}%")
                Slider(prefs.cardOpacity, { repository.setOpacity(it); changed() }, valueRange = .35f..1f)
                Text("背景模糊度 ${prefs.backgroundBlur.toInt()}dp")
                Slider(prefs.backgroundBlur, { repository.setBackgroundBlur(it); changed() }, valueRange = 0f..32f)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(chooseBackground) { Text(if (prefs.background == null) "自定义背景" else "更换背景") }
                    if (prefs.background != null) OutlinedButton({ repository.setBackground(null); changed() }) { Text("清除") }
                }
            }
        }
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = prefs.cardOpacity))) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("APK 存储位置", style = MaterialTheme.typography.titleMedium)
                listOf(StorageMode.INTERNAL to "应用内部存储", StorageMode.EXTERNAL to "外部存储文件夹", StorageMode.DOWNLOAD_APKS to "Download/apks").forEach { (mode, label) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.RadioButton(prefs.storage == mode, { repository.setStorage(mode); changed() })
                        Column { Text(label); Text(when (mode) { StorageMode.INTERNAL -> "私有目录"; StorageMode.EXTERNAL -> "通过系统选择器授权目录"; StorageMode.DOWNLOAD_APKS -> "先选择 Download 文件夹" }, style = MaterialTheme.typography.bodySmall) }
                    }
                    if (prefs.storage == mode && mode != StorageMode.INTERNAL) OutlinedButton({ folderPicker.launch(null) }) { Text(if (prefs.downloadTree == null) "授权文件夹" else "更换授权文件夹") }
                }
                if (prefs.storage != StorageMode.INTERNAL && prefs.downloadTree == null) Text("选择文件夹后才能保存。Download/apks 模式会在授权目录下创建 apks 子目录。", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
        Text("密钥库始终保存在应用私有目录并由 Android Keystore 加密。Download/apks 模式会在选定的 Download 根目录下创建 apks 文件夹。", style = MaterialTheme.typography.bodySmall)
    }
}

private fun displayName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) return it.getString(0) }
    return DocumentFile.fromSingleUri(context, uri)?.name ?: "selected.apk"
}

private fun signedOutputName(name: String): String {
    val leaf = name.substringAfterLast('/').substringAfterLast('\\')
    val clean = leaf.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "selected.apk" }
    val stem = clean.substringBeforeLast('.', clean).ifBlank { "selected" }
    return "signed-${stem.take(160)}.apk"
}

private fun importedAlias(value: String): String {
    val normalized = value.map { if (it.isLetterOrDigit() || it == '.' || it == '_' || it == '-') it else '_' }.joinToString("")
    return normalized.take(40).ifBlank { "imported-key" }
}

private fun loadBackground(context: Context, uri: Uri): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = android.graphics.Bitmap.Config.RGB_565 }
    return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options)?.asImageBitmap() }
}
