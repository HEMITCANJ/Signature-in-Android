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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.*
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.blur
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.tween
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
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
    var deleteTarget by remember { mutableStateOf<SavedKey?>(null) }; var deleteSecondConfirm by remember { mutableStateOf(false) }; var deleteConfirmTarget by remember { mutableStateOf<SavedKey?>(null) }
    var taskDialog by remember { mutableStateOf<SigningTask?>(null) }
    val taskRuntime = remember { TaskRuntime() }
    val tasksFlow = remember { MutableStateFlow(emptyList<SigningTask>()) }
    var pendingExport by remember { mutableStateOf<SavedKey?>(null) }
    var pendingExportTaskId by remember { mutableStateOf<String?>(null) }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-pkcs12")) { uri ->
        val item = pendingExport
        val taskId = pendingExportTaskId
        pendingExport = null
        pendingExportTaskId = null
        if (item != null && taskId != null && uri == null) {
            tasksFlow.update { updateTaskState(it, SigningTask(taskId, "导出密钥：${item.alias}", TaskState.CANCELED, .05f, "已取消")) }
        }
        if (uri != null && item != null && taskId != null) {
            val exportJob = scope.launch {
            try {
                withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                    tasksFlow.update { updateTaskState(it, SigningTask(taskId, "导出密钥：${item.alias}", TaskState.RUNNING, .55f, "解密并写入备份")) }
                }
                withContext(Dispatchers.IO) {
                    val bytes = keyRepo.read(item)
                    try {
                        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
                            ?: error("无法写入导出文件")
                    } finally { bytes.fill(0) }
                }
                withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                    tasksFlow.update { updateTaskState(it, SigningTask(taskId, "导出密钥：${item.alias}", TaskState.SUCCESS, 1f, "完成")) }
                    message = "已导出 ${item.alias}。备份仍使用原密钥密码，请将文件与密码分开保管。"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                    tasksFlow.update { updateTaskState(it, SigningTask(taskId, "导出密钥：${item.alias}", TaskState.FAILED, .55f, "导出失败", e.message)) }
                    message = "导出失败：${e.message ?: "无法保存密钥库"}"
                }
            }
            }
            taskRuntime.register(taskId, exportJob)
        }
    }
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
            bitmap.value?.let {
                val imageModifier = if (prefs.backgroundBlur > 0f) Modifier.fillMaxSize().blur(prefs.backgroundBlur.dp) else Modifier.fillMaxSize()
                Image(it, null, imageModifier, contentScale = ContentScale.Crop, alpha = .22f)
            }
        }
        Scaffold(
            containerColor = Color.Transparent,
            topBar = { TopAppBar(title = { Text("signature in Android") }, colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent), actions = { IconButton({ message = "signature in Android 0.0.2b2-dock · GPL-3.0\n本软件按原样提供，不附带任何明示或默示担保。" }) { Icon(Icons.Default.Lock, "关于") } }) },
            bottomBar = { DockNavigation(tab) { tab = it } },
            floatingActionButton = { if (tab == 0) FloatingActionButton({ showCreate = true }) { Icon(Icons.Default.Add, "创建密钥") } }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                if (tab == 0) TaskSummary(tasksFlow) { tab = 3 }
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        val direction = if (targetState >= initialState) 1 else -1
                        (fadeIn(tween(180)) + slideInHorizontally(tween(220)) { direction * it / 10 }) togetherWith
                            (fadeOut(tween(120)) + slideOutHorizontally(tween(160)) { -direction * it / 12 })
                    },
                    label = "page-transition",
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) { page ->
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        Spacer(Modifier.height(12.dp))
                        when (page) {
                            0 -> KeyList(keys, prefs.cardOpacity, { showImport = true }, { deleteTarget = it }) { item ->
                                pendingExport = item
                                val taskId = java.util.UUID.randomUUID().toString()
                                pendingExportTaskId = taskId
                                tasksFlow.update { updateTaskState(it, SigningTask(taskId, "导出密钥：${item.alias}", TaskState.RUNNING, .05f, "等待选择保存位置")) }
                                exportPicker.launch("${importedAlias(item.alias)}.p12")
                            }
                            1 -> SignPanel(context, keys, prefs, preferenceRepo, scope, taskRuntime) { changedTask ->
                                tasksFlow.update { updateTaskState(it, changedTask) }
                            }
                            2 -> SettingsPanel(context, prefs, preferenceRepo, onPrefsChanged, { backgroundPicker.launch(arrayOf("image/*")) })
                            else -> TaskList(tasksFlow, prefs.cardOpacity) { taskDialog = it }
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    }
    if (showCreate) CreateKeyDialog(onCancel = { showCreate = false }) { request ->
        showCreate = false
        val taskId = java.util.UUID.randomUUID().toString()
        val taskTitle = "创建密钥：${request.alias}"
        tasksFlow.update { updateTaskState(it, SigningTask(taskId, taskTitle, TaskState.RUNNING, .08f, "准备密钥参数")) }
        val createJob = scope.launch {
            val progress = java.util.concurrent.atomic.AtomicReference(.08f to "准备密钥参数")
            try {
                val created = supervisorScope {
                    val creation = async(Dispatchers.IO) { SigningEngine.createKey(request, keyRepo, progress) }
                    while (!creation.isCompleted) {
                        val (value, stage) = progress.get()
                        val previous = tasksFlow.value.firstOrNull { it.id == taskId }
                        if (previous?.stage != stage || previous.progress < value - .06f) {
                            tasksFlow.update { updateTaskState(it, SigningTask(taskId, taskTitle, TaskState.RUNNING, value, stage)) }
                        }
                        delay(90)
                    }
                    creation.await()
                }
                keys = keyRepo.list()
                val info = "alias=${created.alias}\nname=${request.name}\norganization=${request.organization}\ncountry=${request.country}\npassword=${String(request.password)}\nvalidityDays=${request.days}"
                clipboard.setText(AnnotatedString(info))
                message = "All key information has been copied, please keep it properly.\n已复制您的密钥的全部信息，请妥善保管。"
                tasksFlow.update { updateTaskState(it, SigningTask(taskId, taskTitle, TaskState.SUCCESS, 1f, "完成并复制密钥信息")) }
            } catch (e: CancellationException) {
                tasksFlow.update { updateTaskState(it, SigningTask(taskId, taskTitle, TaskState.CANCELED, progress.get().first, "已取消")) }
                throw e
            } catch (e: Exception) {
                message = e.message ?: "创建失败"
                tasksFlow.update { updateTaskState(it, SigningTask(taskId, taskTitle, TaskState.FAILED, .35f, "失败", e.message)) }
            } finally { request.password.fill('\u0000') }
        }
        taskRuntime.register(taskId, createJob)
    }
    if (showImport) ImportKeyDialog(context, keyRepo, scope, taskRuntime, { showImport = false }, { keys = keyRepo.list(); showImport = false; message = "密钥已导入" }) { changedTask ->
        tasksFlow.update { updateTaskState(it, changedTask) }
    }
    message?.let { AlertDialog(onDismissRequest = { message = null }, title = { Text("提示") }, text = { Text(it) }, confirmButton = { Button({ message = null }) { Text("知道了") } }) }
    deleteTarget?.let { item -> AlertDialog(onDismissRequest = { deleteTarget = null }, title = { Text("删除密钥？") }, text = { Text("将删除 ${item.displayName} 的本地密钥文件。此操作不可恢复。") }, dismissButton = { OutlinedButton({ deleteTarget = null }) { Text("取消") } }, confirmButton = { Button({ deleteConfirmTarget = item; deleteTarget = null; deleteSecondConfirm = true }) { Text("继续") } }) }
    if (deleteSecondConfirm) AlertDialog(onDismissRequest = { deleteSecondConfirm = false; deleteConfirmTarget = null }, title = { Text("再次确认删除") }, text = { Text("确定永久删除该密钥吗？") }, dismissButton = { OutlinedButton({ deleteSecondConfirm = false; deleteConfirmTarget = null }) { Text("取消") } }, confirmButton = { Button({ deleteSecondConfirm = false; deleteConfirmTarget?.let { keyRepo.delete(it); keys = keyRepo.list(); message = "密钥已删除" }; deleteConfirmTarget = null }) { Text("永久删除") } })
    taskDialog?.let { task -> AlertDialog(onDismissRequest = { taskDialog = null }, title = { Text(task.title) }, text = { Text(task.error ?: task.stage) }, dismissButton = { OutlinedButton({ taskDialog = null }) { Text("关闭") } }, confirmButton = { if (task.state == TaskState.RUNNING) Button({ taskRuntime.cancel(task.id); tasksFlow.update { updateTaskState(it, task.copy(state = TaskState.CANCELED, stage = "已取消")) }; taskDialog = null }) { Text("取消任务") } else Button({ tasksFlow.update { list -> list.filterNot { it.id == task.id } }; taskDialog = null }) { Text("从列表移除") } }) }
}

@Composable private fun TaskList(tasks: List<SigningTask>, opacity: Float, onTaskClick: (SigningTask) -> Unit) {
    Text("多任务", style = MaterialTheme.typography.headlineSmall)
    Text(if (tasks.isEmpty()) "暂无任务" else "创建密钥、导入密钥和 APK 签名都会显示在这里。", color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(12.dp))
    if (tasks.isEmpty()) return
    val visible = tasks.filter { it.state == TaskState.RUNNING }.asReversed() +
        tasks.filter { it.state != TaskState.RUNNING }.takeLast(30).asReversed()
    visible.forEach { task -> key(task.id) {
        Card(Modifier.fillMaxWidth().padding(bottom = 8.dp).clickable { onTaskClick(task) }, shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = opacity))) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (task.state == TaskState.RUNNING) PhotoWidgetSpinner()
                else Icon(Icons.Default.Lock, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.secondary)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(task.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${(task.progress * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                    }
                    Text(listOfNotNull(task.stage, task.error).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = if (task.state == TaskState.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    MorphingProgressBar(task.progress, task.state == TaskState.RUNNING)
                }
            }
        }
    } }
}

@Composable private fun TaskList(tasksFlow: MutableStateFlow<List<SigningTask>>, opacity: Float, onTaskClick: (SigningTask) -> Unit) {
    val tasks by tasksFlow.collectAsState()
    TaskList(tasks, opacity, onTaskClick)
}

@Composable
private fun TaskSummary(tasksFlow: MutableStateFlow<List<SigningTask>>, onClick: () -> Unit) {
    val tasks by tasksFlow.collectAsState()
    if (tasks.none { it.state == TaskState.RUNNING }) return
    val running = tasks.count { it.state == TaskState.RUNNING }
    val progress = tasks.filter { it.state == TaskState.RUNNING }.map { it.progress }.average().toFloat()
    Surface(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).clickable(onClick = onClick), color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .92f)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("$running 个任务正在进行", style = MaterialTheme.typography.labelLarge)
                Text("查看全部", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            MorphingProgressBar(progress, true)
        }
    }
}

@Composable
private fun DockNavigation(selected: Int, onSelected: (Int) -> Unit) {
    val items = listOf("密钥" to Icons.Default.Lock, "签名" to Icons.Default.Lock, "设置" to Icons.Default.Settings, "任务" to Icons.Default.Lock)
    var dragX by remember { mutableFloatStateOf(0f) }
    Surface(color = Color.Transparent) {
        BoxWithConstraints(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 28.dp, vertical = 5.dp).clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(4.dp)) {
            val itemWidth = maxWidth / items.size
            val density = androidx.compose.ui.platform.LocalDensity.current
            val slotPx = with(density) { itemWidth.toPx() }.coerceAtLeast(1f)
            val jelly by animateFloatAsState(if (dragX != 0f) 1.03f else 1f, spring(dampingRatio = .6f, stiffness = 450f), label = "dock-jelly")
            val dragState = rememberUpdatedState(selected)
            val onSelectState = rememberUpdatedState(onSelected)
            Box(Modifier.fillMaxWidth().height(46.dp).pointerInput(items.size) {
                var accumulated = 0f
                detectDragGestures(onDrag = { change, amount ->
                    change.consume(); accumulated += amount.x
                    dragX = accumulated.coerceIn(-size.width.toFloat(), size.width.toFloat())
                }, onDragEnd = {
                    val current = dragState.value
                    val target = (current + kotlin.math.round(accumulated / slotPx).toInt()).coerceIn(0, items.lastIndex)
                    accumulated = 0f; dragX = 0f
                    if (target != current) onSelectState.value(target)
                }, onDragCancel = { accumulated = 0f; dragX = 0f })
            }) {
            val indicatorOffset = itemWidth * selected
            Surface(
                Modifier.offset(x = indicatorOffset + with(density) { dragX.toDp() }).width(itemWidth).height(46.dp).graphicsLayer {
                    val stretch = 1f + (kotlin.math.abs(dragX) / slotPx).coerceAtMost(1f) * .035f
                    scaleX = jelly * stretch
                    scaleY = jelly / stretch
                }.padding(1.dp),
                shape = RoundedCornerShape(23.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {}
            Row(Modifier.fillMaxWidth().height(46.dp).selectableGroup(), horizontalArrangement = Arrangement.SpaceEvenly) {
                items.forEachIndexed { index, item ->
                    val active = selected == index
                    val foreground = if (active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(23.dp)).selectable(active, role = Role.Tab) { onSelected(index) }.padding(vertical = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(item.second, null, tint = foreground)
                        Text(item.first, style = MaterialTheme.typography.labelSmall, color = foreground)
                    }
                }
            }
            }
        }
    }
}

private fun updateTaskState(current: List<SigningTask>, changed: SigningTask): List<SigningTask> =
    if (current.any { it.id == changed.id }) current.map { if (it.id == changed.id) changed else it } else current + changed

@Composable
private fun PhotoWidgetSpinner() {
    val transition = rememberInfiniteTransition(label = "photo-widget-spinner")
    val rotation by transition.animateFloat(0f, 360f, infiniteRepeatable(tween(1900, easing = LinearEasing)), label = "photo-widget-rotation")
    val primary = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(40.dp).padding(2.dp)) {
        val radius = size.minDimension / 2f
        val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
        val path = Path()
        val lobes = 8
        repeat(lobes) { index ->
            val angle = Math.toRadians((rotation + index * 360f / lobes).toDouble())
            val nextAngle = Math.toRadians((rotation + (index + .72f) * 360f / lobes).toDouble())
            val innerRadius = radius * .36f
            val outerRadius = radius * .9f
            val start = androidx.compose.ui.geometry.Offset(center.x + innerRadius * kotlin.math.cos(angle).toFloat(), center.y + innerRadius * kotlin.math.sin(angle).toFloat())
            val end = androidx.compose.ui.geometry.Offset(center.x + outerRadius * kotlin.math.cos(nextAngle).toFloat(), center.y + outerRadius * kotlin.math.sin(nextAngle).toFloat())
            if (index == 0) path.moveTo(start.x, start.y) else path.lineTo(start.x, start.y)
            path.quadraticTo(center.x + radius * kotlin.math.cos(angle).toFloat(), center.y + radius * kotlin.math.sin(angle).toFloat(), end.x, end.y)
        }
        path.close(); drawPath(path, primary)
    }
}

@Composable
private fun MorphingProgressBar(progress: Float, running: Boolean) {
    val curveAmount = if (running) rememberInfiniteTransition(label = "curve-line-progress").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "curve-amount"
    ) else null
    val animatedProgress by animateFloatAsState(progress.coerceIn(0f, 1f), tween(360), label = "progress-value")
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .22f)
    Canvas(Modifier.fillMaxWidth().height(12.dp)) {
        val y = size.height / 2f
        drawLine(track, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), strokeWidth = size.height * .55f, cap = StrokeCap.Round)
        val end = size.width * animatedProgress
        val amplitude = size.height * .65f * (curveAmount?.value ?: 0f)
        val path = Path().apply {
            moveTo(0f, y)
            cubicTo(end * .28f, y - amplitude, end * .72f, y + amplitude, end, y)
        }
        drawPath(path, primary, style = androidx.compose.ui.graphics.drawscope.Stroke(size.height * .55f, cap = StrokeCap.Round))
    }
}

@Composable
private fun KeyList(keys: List<SavedKey>, opacity: Float, onImport: () -> Unit, onDelete: (SavedKey) -> Unit, onExport: (SavedKey) -> Unit) {
    Text("签名密钥", style = MaterialTheme.typography.headlineSmall)
    Text("PKCS#12 私钥保存在应用私有目录，并由 Android Keystore 加密。", color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(12.dp)); OutlinedButton(onImport) { Text("导入 PKCS#12 / JKS 密钥") }
    if (keys.isEmpty()) Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = opacity))) {
        Column(Modifier.padding(20.dp)) { Text("还没有密钥", style = MaterialTheme.typography.titleMedium); Text("点击右下角 + 创建 RSA 2048 密钥。") }
    } else keys.forEach { key ->
        Card(Modifier.fillMaxWidth().padding(bottom = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = opacity))) {
            Column(Modifier.padding(16.dp)) {
                Text(key.displayName, style = MaterialTheme.typography.titleMedium)
                Text("别名：${key.alias}")
                Text("PKCS#12", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedButton(onClick = { onExport(key) }) { Text("导出 .p12") }; IconButton(onClick = { onDelete(key) }) { Icon(Icons.Default.Delete, "删除") } }
            }
        }
    }
}

@Composable
private fun CreateKeyDialog(onCancel: () -> Unit, onCreate: (KeyRequest) -> Unit) {
    var alias by remember { mutableStateOf("") }; var name by remember { mutableStateOf("") }; var organization by remember { mutableStateOf("") }; var country by remember { mutableStateOf("CN") }; var password by remember { mutableStateOf("") }; var confirm by remember { mutableStateOf("") }; var days by remember { mutableStateOf("3650") }; var algorithm by remember { mutableStateOf(KeyAlgorithm.RSA2048) }; var algorithmOpen by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onCancel, title = { Text("创建签名密钥") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(alias, { alias = it }, label = { Text("别名") }, singleLine = true)
            OutlinedTextField(name, { name = it }, label = { Text("证书名称") }, singleLine = true)
            OutlinedTextField(organization, { organization = it }, label = { Text("组织名") }, singleLine = true)
            OutlinedTextField(country, { country = it.take(2).uppercase() }, label = { Text("国家代码（2 位）") }, singleLine = true)
            OutlinedTextField(password, { password = it }, label = { Text("密钥密码（至少 6 位）") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
            OutlinedTextField(confirm, { confirm = it }, label = { Text("确认密钥密码") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, isError = confirm.isNotEmpty() && confirm != password)
            OutlinedTextField(days, { days = it.filter(Char::isDigit) }, label = { Text("有效期（天）") }, singleLine = true)
            ExposedDropdownMenuBox(algorithmOpen, { algorithmOpen = it }) {
                OutlinedTextField(algorithm.label, {}, readOnly = true, label = { Text("密钥类型") }, modifier = Modifier.menuAnchor().fillMaxWidth())
                DropdownMenu(algorithmOpen, { algorithmOpen = false }) { KeyAlgorithm.entries.forEach { item -> DropdownMenuItem(text = { Text(item.label) }, onClick = { algorithm = item; algorithmOpen = false }) } }
            }
        } }, confirmButton = { Button(enabled = password == confirm && password.length >= 6, onClick = { onCreate(KeyRequest(alias.trim(), name.trim(), organization.trim(), country.trim(), password.toCharArray(), days.toIntOrNull() ?: 3650, algorithm)) }) { Text("创建") } }, dismissButton = { OutlinedButton(onCancel) { Text("取消") } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportKeyDialog(context: Context, repository: KeyStoreRepository, operationScope: CoroutineScope, runtime: TaskRuntime, onCancel: () -> Unit, onImported: () -> Unit, updateTask: (SigningTask) -> Unit) {
    var file by remember { mutableStateOf<Uri?>(null) }; var alias by remember { mutableStateOf("") }; var name by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }; var format by remember { mutableStateOf("PKCS12") }; var formatOpen by remember { mutableStateOf(false) }; var importing by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file = it }
    AlertDialog(onDismissRequest = { if (!importing) onCancel() }, title = { Text("导入 PKCS#12 / JKS 密钥") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ExposedDropdownMenuBox(formatOpen, { formatOpen = it }) {
            OutlinedTextField(format, {}, readOnly = true, label = { Text("密钥库类型") }, modifier = Modifier.menuAnchor().fillMaxWidth())
            DropdownMenu(formatOpen, { formatOpen = false }) { listOf("PKCS12" to "P12 / PFX", "JKS" to "Java KeyStore", "JCEKS" to "JCE KeyStore").forEach { (value, label) -> DropdownMenuItem(text = { Text(label) }, onClick = { format = value; formatOpen = false }) } }
        }
        OutlinedButton({ picker.launch(arrayOf("application/x-pkcs12", "application/x-java-keystore", "application/octet-stream")) }) { Text(file?.let { displayName(context, it) } ?: "选择密钥文件") }
        OutlinedTextField(alias, { alias = it }, label = { Text("别名（可留空，使用密钥库第一个私钥）") }, singleLine = true)
        OutlinedTextField(name, { name = it }, label = { Text("显示名称") }, singleLine = true)
        OutlinedTextField(password, { password = it }, label = { Text("密钥库密码") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
    } }, confirmButton = { Button(enabled = !importing && file != null && name.isNotBlank(), onClick = {
        importing = true
        val uri = file ?: return@Button
        val formatName = format
        val requestedAlias = alias.trim()
        val displayName = name.trim()
        val passwordChars = password.toCharArray()
        password = ""
        val taskId = java.util.UUID.randomUUID().toString()
        val taskTitle = "导入密钥：$displayName"
        updateTask(SigningTask(taskId, taskTitle, TaskState.RUNNING, .08f, "读取密钥文件"))
        val importJob = operationScope.launch {
            var progress = .08f
            try {
                withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            require(out.size() + count <= 10 * 1024 * 1024) { "密钥库文件超过 10 MB" }
                            out.write(buffer, 0, count)
                        }
                        out.toByteArray()
                    } ?: error("无法读取密钥文件")
                    withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                        progress = .45f
                        updateTask(SigningTask(taskId, taskTitle, TaskState.RUNNING, progress, "验证密钥库和证书链"))
                    }
                    val source = try { KeyStore.getInstance(formatName).apply { load(bytes.inputStream(), passwordChars) } }
                    finally { bytes.fill(0) }
                    val sourceAlias = requestedAlias.ifBlank {
                            java.util.Collections.list(source.aliases()).firstOrNull { entry ->
                                source.isKeyEntry(entry) && runCatching { source.getKey(entry, passwordChars) is java.security.PrivateKey }.getOrDefault(false)
                            } ?: kotlin.error("密钥库中没有私钥条目")
                        }
                        val privateKey = source.getKey(sourceAlias, passwordChars) as? java.security.PrivateKey ?: kotlin.error("选中的条目不是私钥")
                        val chain = source.getCertificateChain(sourceAlias) ?: kotlin.error("找不到证书链")
                    val targetAlias = importedAlias(sourceAlias)
                    val converted = KeyStore.getInstance("PKCS12").apply { load(null, null); setKeyEntry(targetAlias, privateKey, passwordChars, chain) }
                    val out = java.io.ByteArrayOutputStream(); converted.store(out, passwordChars)
                    val encryptedInput = out.toByteArray()
                    try {
                        withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                            progress = .82f
                            updateTask(SigningTask(taskId, taskTitle, TaskState.RUNNING, progress, "加密保存密钥"))
                        }
                        repository.import(targetAlias, displayName, encryptedInput)
                    } finally { encryptedInput.fill(0) }
                }
                withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                    importing = false
                    progress = 1f
                    updateTask(SigningTask(taskId, taskTitle, TaskState.SUCCESS, 1f, "完成"))
                    onImported()
                }
            } catch (e: CancellationException) {
                withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                    importing = false
                    updateTask(SigningTask(taskId, taskTitle, TaskState.CANCELED, progress, "已取消"))
                }
                throw e
            }
            catch (e: Exception) {
                withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                    importing = false
                    updateTask(SigningTask(taskId, taskTitle, TaskState.FAILED, progress, "导入失败", e.message))
                }
            } finally { passwordChars.fill('\u0000') }
        }
        runtime.register(taskId, importJob)
    }) { if (importing) androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text("导入") } }, dismissButton = { OutlinedButton(enabled = !importing, onClick = onCancel) { Text("取消") } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SignPanel(context: Context, keys: List<SavedKey>, prefs: UserPreferences, preferences: PreferencesRepository, operationScope: CoroutineScope, runtime: TaskRuntime, updateTask: (SigningTask) -> Unit) {
    var apk by remember { mutableStateOf<Uri?>(null) }; var selected by remember(keys) { mutableStateOf(keys.firstOrNull()) }; var password by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }; var signing by remember { mutableStateOf(false) }; var v1 by remember { mutableStateOf(true) }; var v2 by remember { mutableStateOf(true) }; var v3 by remember { mutableStateOf(true) }; var v4 by remember { mutableStateOf(false) }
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
        val signingJob = operationScope.launch {
            try {
                withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                    updateTask(SigningTask(taskId, taskTitle, TaskState.RUNNING, 0.12f, "读取 APK"))
                }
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
                        withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                            updateTask(SigningTask(taskId, taskTitle, TaskState.RUNNING, 0.42f, "生成签名"))
                        }
                        SigningEngine.sign(input, signedOutput, KeyStoreRepository(context).read(key), key.alias, signingPassword, SignOptions(v1, v2, v3, v4))
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        val baseName = signedOutputName(displayName(context, source))
                        val outputTree = if (prefs.storage == StorageMode.INTERNAL) null else if (prefs.storage == StorageMode.DOWNLOAD_APKS) {
                            resolveDownloadApks(context, destination!!)
                        } else {
                            DocumentFile.fromTreeUri(context, destination!!) ?: error("无法打开授权目录")
                        }
                        withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                            updateTask(SigningTask(taskId, taskTitle, TaskState.RUNNING, 0.82f, "写入输出文件"))
                        }
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        val idsigFile = File(signedOutput.path + ".idsig")
                        if (v4 && !idsigFile.exists()) error("v4 签名未生成 .idsig 文件")
                        val apkUri = if (prefs.storage == StorageMode.INTERNAL) {
                            val target = File(context.filesDir, baseName)
                            val temporaryTarget = File(context.filesDir, ".$baseName.${java.util.UUID.randomUUID()}.tmp")
                            try {
                                signedOutput.inputStream().use { sourceInput -> temporaryTarget.outputStream().use { targetOutput -> sourceInput.copyTo(targetOutput) } }
                                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                if (!temporaryTarget.renameTo(target)) error("无法完成 APK 原子保存")
                            } finally { temporaryTarget.delete() }
                            Uri.fromFile(target)
                        } else {
                            writeDocument(context, outputTree!!, baseName, "application/vnd.android.package-archive", signedOutput.inputStream())
                        }
                        if (v4 && outputTree != null) writeDocument(context, outputTree, "$baseName.idsig", "application/octet-stream", idsigFile.inputStream())
                        else if (v4 && idsigFile.exists() && prefs.storage == StorageMode.INTERNAL) idsigFile.copyTo(File(context.filesDir, "$baseName.idsig"), overwrite = true)
                        apkUri.toString()
                    } finally { input.delete(); output?.let { File(it.path + ".idsig").delete(); it.delete() } }
                }
                withContext(kotlinx.coroutines.Dispatchers.Main.immediate) { updateTask(SigningTask(taskId, taskTitle, TaskState.SUCCESS, 1f, "完成")) }
                updateTask(SigningTask(taskId, taskTitle, TaskState.SUCCESS, 1f, "完成：$savedPath" + if (v4) "（.idsig 已保存）" else ""))
            } catch (e: CancellationException) {
                withContext(kotlinx.coroutines.Dispatchers.Main.immediate) { updateTask(SigningTask(taskId, taskTitle, TaskState.CANCELED, .42f, "已取消")) }
                throw e
            } catch (e: Exception) {
                withContext(kotlinx.coroutines.Dispatchers.Main.immediate) { updateTask(SigningTask(taskId, taskTitle, TaskState.FAILED, .82f, "失败", e.message)) }
                updateTask(SigningTask(taskId, taskTitle, TaskState.FAILED, .82f, "签名失败", e.message))
            } finally { signingPassword.fill('\u0000'); withContext(kotlinx.coroutines.Dispatchers.Main.immediate) { signing = false } }
        }
        runtime.register(taskId, signingJob)
        signing = false
    }) { Text("签名并在后台运行") }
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
