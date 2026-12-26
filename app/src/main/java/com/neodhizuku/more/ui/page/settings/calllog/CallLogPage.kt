package com.neodhizuku.more.ui.page.settings.calllog

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.activity.compose.BackHandler

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import com.neodhizuku.more.ui.theme.combine
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.ArrowBack
import androidx.compose.material.icons.automirrored.twotone.Send
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.twotone.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.neodhizuku.more.ui.component.NeoIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Text
import com.neodhizuku.more.ui.component.NeoTextButton
import com.neodhizuku.more.ui.component.NeoOutlinedButton
import androidx.compose.material3.TopAppBar
import com.neodhizuku.more.ui.component.NeoCard
import com.neodhizuku.more.ui.component.NeoEntryIndicator

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp


import com.neodhizuku.more.R
import com.neodhizuku.more.data.settings.model.room.entity.AuditEntity
import com.neodhizuku.more.data.settings.model.room.entity.RuntimeLogEntity
import com.neodhizuku.more.server.AuditLogStore

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 两个标签页 */
private enum class LogTab { Audit, Runtime }

/**
 * 调用记录页。
 * 两个 Tab：调用记录（第三方应用调用过哪些能力）、运行日志（服务端自身日志）。
 * 分组层级：
 * 最新的日期在最上面；长按卡片可复制该卡片的全部文本。
 * 未激活时也能查看运行日志。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallLogPage(
    windowInsets: WindowInsets,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    startOnRuntime: Boolean = false,
    viewModel: CallLogViewModel = org.koin.androidx.compose.koinViewModel()
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        viewModel.collect()
    }

    var tab by remember { mutableStateOf(if (startOnRuntime) LogTab.Runtime else LogTab.Audit) }
    var clearConfirm by remember { mutableStateOf(false) }
    // 调用记录二级页：按应用查看该应用的全部日志；不新增路由，随页面状态进出
    var detailPackage by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = detailPackage != null) { detailPackage = null }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (detailPackage == null) stringResource(R.string.nav_call_log)
                        else appLabel(context, detailPackage!!)
                    )
                },
                navigationIcon = {
                    if (detailPackage != null) {
                        NeoIconButton(onClick = { detailPackage = null }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.TwoTone.ArrowBack,
                                contentDescription = null
                            )
                        }
                    }
                },
                actions = {
                    if (detailPackage == null) {
                        NeoIconButton(onClick = {
                            scope.launch {
                                val uri = withContext(Dispatchers.IO) {
                                    buildLogZip(context, state.audit, state.runtime)
                                }
                                if (uri == null) {
                                    Toast.makeText(
                                        context,
                                        R.string.call_log_export_failed,
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    shareLogZip(context, uri)
                                }
                            }
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.TwoTone.Send,
                                contentDescription = stringResource(R.string.call_log_export)
                            )
                        }
                        NeoIconButton(onClick = { clearConfirm = true }) {
                            Icon(
                                imageVector = Icons.TwoTone.Delete,
                                contentDescription = stringResource(R.string.call_log_clear)
                            )
                        }
                    }
                }
            )
        }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (detailPackage == null) {
                PrimaryTabRow(selectedTabIndex = tab.ordinal) {
                    Tab(
                        selected = tab == LogTab.Audit,
                        onClick = { tab = LogTab.Audit },
                        text = { Text(stringResource(R.string.call_log_tab_audit), maxLines = 1) }
                    )
                    Tab(
                        selected = tab == LogTab.Runtime,
                        onClick = { tab = LogTab.Runtime },
                        text = { Text(stringResource(R.string.call_log_tab_runtime), maxLines = 1) }
                    )
                }
            }

            when {
                detailPackage != null -> AuditDetail(
                    entries = state.audit.filter { it.packageName == detailPackage },
                    contentPadding = contentPadding,
                    loggingDisabled = state.appDailyLogLimit == 0
                )
                tab == LogTab.Audit -> AuditAppList(
                    entries = state.audit,
                    contentPadding = contentPadding,
                    loggingDisabled = state.appDailyLogLimit == 0,
                    onOpenApp = { detailPackage = it }
                )
                // 运行日志不受「关闭调用记录日志」影响，但单日上限同样生效
                else -> RuntimeList(state.runtime, contentPadding)
            }
        }
    }

    if (clearConfirm) {
        com.neodhizuku.more.ui.component.NeoAlertDialog(
            onDismissRequest = { clearConfirm = false },
            confirmButton = {
                NeoTextButton(onClick = {
                    clearConfirm = false
                    viewModel.clearAll()
                }, text = stringResource(R.string.confirm))
            },
            dismissButton = {
                NeoTextButton(onClick = { clearConfirm = false }, text = stringResource(R.string.cancel))
            },
            title = { Text(stringResource(R.string.call_log_clear)) },
            text = { Text(stringResource(R.string.call_log_clear_confirm)) }
        )
    }
}

/* ------------------------------ 时间工具 ------------------------------ */

private fun dayStart(timestamp: Long): Long = Calendar.getInstance().apply {
    timeInMillis = timestamp
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun dayLabel(timestamp: Long): String {
    val today = dayStart(System.currentTimeMillis())
    val target = dayStart(timestamp)
    return when (target) {
        today -> "今天"
        today - 24 * 3600 * 1000L -> "昨天"
        else -> SimpleDateFormat("M月d日", Locale.getDefault()).format(Date(timestamp))
    }
}

private fun formatClock(timestamp: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestamp))

private fun formatClockMs(timestamp: Long): String =
    SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date(timestamp))

/**
 * 两级分组：先按自然日，日內再按 `subKey` 分。
 * 会出现 component1() 歧义，显式类型更容易稳定编译。
 */
private class SubGroup<T>(val key: Long, val items: List<T>)

private class DayGroup<T>(val day: Long, val subGroups: List<SubGroup<T>>)

private fun <T> groupByDayThenBy(
    entries: List<T>,
    timeOf: (T) -> Long,
    subKey: (T) -> Long
): List<DayGroup<T>> {
    val byDay = LinkedHashMap<Long, MutableList<T>>()
    entries.forEach { item ->
        byDay.getOrPut(dayStart(timeOf(item))) { mutableListOf() }.add(item)
    }
    return byDay.map { entry ->
        val bySub = LinkedHashMap<Long, MutableList<T>>()
        entry.value.forEach { item ->
            bySub.getOrPut(subKey(item)) { mutableListOf() }.add(item)
        }
        DayGroup(entry.key, bySub.map { SubGroup(it.key, it.value) })
    }
}

private fun appLabel(context: Context, packageName: String): String = runCatching {
    val pm = context.packageManager
    val info = pm.getApplicationInfo(packageName, 0)
    pm.getApplicationLabel(info).toString()
}.getOrNull() ?: packageName

private fun copyText(context: Context, text: String) {
    runCatching {
        val manager =
            context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        manager.setPrimaryClip(ClipData.newPlainText("NeoDhizuku", text))
        Toast.makeText(context, context.getString(R.string.call_log_copy_done), Toast.LENGTH_SHORT)
            .show()
    }
}

/* ------------------------------ 全部日志导出 ------------------------------ */

private fun exportStamp(): String =
    SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault()).format(Date())

private fun logHeader(title: String, count: Int): String = buildString {
    append("NeoDhizuku ").append(title).append("\n")
    append("Exported: ")
        .append(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date()))
        .append("\n")
    append("Entries: ").append(count.toString()).append("\n")
    append("------------------------------\n")
}

private fun ZipOutputStream.writeTextEntry(name: String, content: String) {
    putNextEntry(ZipEntry(name))
    write(content.toByteArray(Charsets.UTF_8))
    closeEntry()
}

/**
 * 两份全量日志打进一个 zip，返回可通过 FileProvider 分享的 Uri。
 * 包内固定两个文件：call_log.txt（调用记录）、runtime_log.txt（运行日志）。
 * 直接复用页面复制用的文本格式，导出的内容与长按复制一致。
 */
private fun buildLogZip(
    context: Context,
    audit: List<AuditEntity>,
    runtime: List<RuntimeLogEntity>
): Uri? = runCatching {
    val dir = File(context.cacheDir, "fileprovider_temp").apply { mkdirs() }
    val file = File(dir, "NeoDhizuku-logs-${exportStamp()}.zip")
    ZipOutputStream(FileOutputStream(file)).use { zip ->
        zip.writeTextEntry(
            "call_log.txt",
            logHeader("Call log", audit.size) + auditText(audit).ifBlank { "(no entries)" }
        )
        zip.writeTextEntry(
            "runtime_log.txt",
            logHeader("Runtime log", runtime.size) + runtimeText(runtime).ifBlank { "(no entries)" }
        )
    }
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}.getOrNull()

private fun shareLogZip(context: Context, uri: Uri) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/zip"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(
        send,
        context.getString(R.string.call_log_export_chooser)
    ).apply { addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    runCatching { context.startActivity(chooser) }
        .onFailure {
            Toast.makeText(context, R.string.call_log_export_failed, Toast.LENGTH_SHORT).show()
        }
}

/* ------------------------------ 调用记录 ------------------------------ */

private data class AuditItem(val entity: AuditEntity, val count: Int)

private fun foldAudit(entries: List<AuditEntity>): List<AuditItem> {
    val order = ArrayList<AuditItem>()
    val index = HashMap<String, Int>()
    entries.forEach { entity ->
        val key = "${entity.timestamp / 1000L}|${entity.uid}|${entity.packageName}" +
            "|${entity.api}|${entity.detail}"
        val at = index[key]
        if (at == null) {
            index[key] = order.size
            order.add(AuditItem(entity, 1))
        } else {
            order[at] = order[at].copy(count = order[at].count + 1)
        }
    }
    return order
}

private fun auditLine(entity: AuditEntity): String = buildString {
    append(formatClock(entity.timestamp)).append("  ").append(entity.packageName)
    append("\n  ").append(AuditLogStore.describe(entity.api))
    if (entity.detail.isNotBlank()) {
        append("\n  ").append(entity.detail)
    }
    if (entity.logExcerpt.isNotBlank()) {
        append("\n").append(entity.logExcerpt)
    }
}

private fun auditText(list: List<AuditEntity>): String =
    list.joinToString("\n") { auditLine(it) }

/**
 * 调用记录顶级页：每个授权应用一张卡片，点击进入该应用的日志详情二级页。
 * 卡片列表下方汇总「共查找到 X 条日志」。
 */
@Composable
private fun AuditAppList(
    entries: List<AuditEntity>,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    loggingDisabled: Boolean = false,
    onOpenApp: (String) -> Unit
) {
    val disabledText = stringResource(R.string.call_log_disabled)
    if (entries.isEmpty()) {
        EmptyHint(if (loggingDisabled) disabledText else stringResource(R.string.call_log_empty))
        return
    }
    val context = LocalContext.current
    // entries 已按时间倒序，groupBy 是 LinkedHashMap，首次出现顺序即最近调用顺序
    val apps = remember(entries) {
        LinkedHashMap<String, MutableList<AuditEntity>>().also { map ->
            entries.forEach { map.getOrPut(it.packageName) { mutableListOf() }.add(it) }
        }.toList()
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp).combine(contentPadding),
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (loggingDisabled) {
            item(key = "logging_disabled") { DisabledHint(disabledText) }
        }
        apps.forEach { (pkg, list) ->
            item(key = "app_$pkg") {
                NeoCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpenApp(pkg) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = appLabel(context, pkg),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = pkg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.call_log_times, list.size),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatClock(list.first().timestamp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        NeoEntryIndicator()
                    }
                }
            }
        }
        item(key = "total") {
            Text(
                text = stringResource(R.string.call_log_total, entries.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

/** 某个应用的日志详情：按自然日分组，天内是折叠后的调用条目。 */
@Composable
private fun AuditDetail(
    entries: List<AuditEntity>,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    loggingDisabled: Boolean = false
) {
    if (entries.isEmpty()) {
        EmptyHint(stringResource(R.string.call_log_empty))
        return
    }
    val disabledText = stringResource(R.string.call_log_disabled)
    val folded = remember(entries) { foldAudit(entries) }
    val grouped = remember(folded) {
        groupByDayThenBy(folded, { it.entity.timestamp }) { it.entity.uid.toLong() }
    }
    val today = dayStart(System.currentTimeMillis())

    LazyColumn(
        contentPadding = PaddingValues(16.dp).combine(contentPadding),
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (loggingDisabled) {
            item(key = "logging_disabled") { DisabledHint(disabledText) }
        }
        grouped.forEach { dayGroup ->
            val dayStartMs = dayGroup.day
            val dayCount = dayGroup.subGroups.sumOf { sub -> sub.items.sumOf { it.count } }
            item(key = "dday_$dayStartMs") {
                DayCard(
                    label = dayLabel(dayStartMs),
                    count = dayCount,
                    defaultExpanded = dayStartMs == today,
                    copyText = auditText(entries.filter { dayStart(it.timestamp) == dayStartMs })
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        dayGroup.subGroups.flatMap { it.items }.forEachIndexed { index, item ->
                            if (index > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }
                            AuditRow(item.entity, item.count)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditRow(entity: AuditEntity, count: Int = 1) {
    var showLog by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = formatClock(entity.timestamp) + if (count > 1) "  ×$count" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = AuditLogStore.describe(entity.api),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
        }
        if (entity.detail.isNotBlank()) {
            Text(
                text = entity.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 60.dp, top = 2.dp)
            )
        }
        if (entity.logExcerpt.isNotBlank()) {
            NeoOutlinedButton(
                onClick = { showLog = !showLog },
                modifier = Modifier.padding(start = 48.dp, top = 4.dp)
            ) {
                Text(stringResource(R.string.call_log_log_excerpt))
            }
            if (showLog) {
                Text(
                    text = entity.logExcerpt,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 60.dp, bottom = 4.dp)
                )
            }
        }
    }
}

/* ------------------------------ 运行日志 ------------------------------ */

/** 运行日志按秒归组：同一秒内的日志并成一张卡 */
private fun secondStart(timestamp: Long): Long = timestamp / 1000L * 1000L

private fun runtimeLine(entity: RuntimeLogEntity): String =
    "${formatClockMs(entity.timestamp)} ${entity.level}/${entity.sub} ${entity.message}"

private fun runtimeText(list: List<RuntimeLogEntity>): String =
    list.joinToString("\n") { runtimeLine(it) }

/**
 * 去重后的一行运行日志。
 * 同一秒内完全相同的日志（同级别、同分类、同内容）只保留一条，
 * 全部展开既没法看也把真正有用的信息淹没了。
 */
private data class RuntimeLineItem(
    val entity: RuntimeLogEntity,
    val count: Int
)

private fun dedupe(list: List<RuntimeLogEntity>): List<RuntimeLineItem> {
    val order = ArrayList<RuntimeLineItem>()
    val index = HashMap<String, Int>()
    list.forEach { entity ->
        val key = "${entity.level}|${entity.sub}|${entity.message}"
        val at = index[key]
        if (at == null) {
            index[key] = order.size
            order.add(RuntimeLineItem(entity, 1))
        } else {
            order[at] = order[at].copy(count = order[at].count + 1)
        }
    }
    return order
}

@Composable
private fun RuntimeList(
    entries: List<RuntimeLogEntity>,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    if (entries.isEmpty()) {
        EmptyHint(stringResource(R.string.call_log_empty_runtime))
        return
    }

    val grouped = remember(entries) {
        groupByDayThenBy(entries, { it.timestamp }) { secondStart(it.timestamp) }
    }
    val today = dayStart(System.currentTimeMillis())

    LazyColumn(
        contentPadding = PaddingValues(16.dp).combine(contentPadding),
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        grouped.forEach { dayGroup ->
            val dayStartMs = dayGroup.day
            val dayCount = dayGroup.subGroups.sumOf { it.items.size }
            item(key = "rday_$dayStartMs") {
                DayCard(
                    label = dayLabel(dayStartMs),
                    count = dayCount,
                    defaultExpanded = dayStartMs == today,
                    copyText = runtimeText(dayGroup.subGroups.flatMap { it.items })
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        dayGroup.subGroups.forEach { secondGroup ->
                            val list = secondGroup.items
                            SecondCard(
                                label = formatClock(secondGroup.key),
                                count = list.size,
                                copyText = runtimeText(list)
                            ) {
                                Column {
                                    dedupe(list).forEach { item ->
                                        RuntimeRow(item.entity, item.count)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RuntimeRow(entity: RuntimeLogEntity, count: Int = 1) {
    val color = when (entity.level) {
        "E" -> MaterialTheme.colorScheme.error
        "W" -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = formatClockMs(entity.timestamp),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "${entity.level}/${entity.sub}",
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = FontFamily.Monospace
            ),
            color = color
        )
        Text(
            text = entity.message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (count > 1) {
            Text(
                text = "×$count",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace
                ),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/* ------------------------------ 通用卡片 ------------------------------ */

/**
 * 可展开、可长按复制的分组卡片。
 * 点击切换展开；长按把 `copyText` 整段复制到剪贴板。
 * 用系统 ClipboardManager 而非 Compose 剪贴板，避免版本差异。
 */
@Composable
private fun ExpandableCard(
    modifier: Modifier = Modifier,
    defaultExpanded: Boolean = false,
    copyText: String,
    header: @Composable (expanded: Boolean) -> Unit,
    content: @Composable () -> Unit
) {
    var expanded by remember { mutableStateOf(defaultExpanded) }
    val context = LocalContext.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .combinedClickable(
                onClick = { expanded = !expanded },
                onLongClick = { copyText(context, copyText) }
            )
            .padding(12.dp)
    ) {
        header(expanded)
        if (expanded) {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun DayCard(
    label: String,
    count: Int,
    defaultExpanded: Boolean,
    copyText: String,
    content: @Composable () -> Unit
) {
    ExpandableCard(
        defaultExpanded = defaultExpanded,
        copyText = copyText,
        header = { expanded ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Filled.KeyboardArrowUp
                        else Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        content = content
    )
}

@Composable
private fun AppCard(
    title: String,
    subtitle: String,
    count: Int,
    latest: String,
    copyText: String,
    content: @Composable () -> Unit
) {
    ExpandableCard(
        defaultExpanded = false,
        copyText = copyText,
        header = { expanded ->
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.call_log_times, count),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = if (expanded) Icons.Filled.KeyboardArrowUp
                            else Icons.Filled.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = latest,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        content = content
    )
}

@Composable
private fun SecondCard(
    label: String,
    count: Int,
    copyText: String,
    content: @Composable () -> Unit
) {
    ExpandableCard(
        defaultExpanded = false,
        copyText = copyText,
        header = { expanded ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = FontFamily.Monospace
                    ),
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.call_log_times, count),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Filled.KeyboardArrowUp
                        else Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        content = content
    )
}

@Composable
private fun EmptyHint(text: String) {
    Box(modifier = Modifier.fillMaxSize()) {
        Text(
            text = text,
            modifier = Modifier.align(Alignment.Center),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** 日志已关闭时，在已有历史记录上方给一条常驻提示。 */
@Composable
private fun DisabledHint(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
