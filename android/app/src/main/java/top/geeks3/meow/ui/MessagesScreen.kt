package top.geeks3.meow.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.IndeterminateCheckBox
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import top.geeks3.meow.data.Message
import top.geeks3.meow.data.formatServerTime
import top.geeks3.meow.data.parseServerTime
import top.geeks3.meow.otp.OtpExtractor
import top.geeks3.meow.push.copyCode
import java.time.Duration
import java.time.LocalDateTime

private data class Confirm(val title: String, val text: String, val label: String, val action: () -> Unit)

@Composable
fun MessagesScreen(vm: MessagesViewModel, toast: (String) -> Unit, modifier: Modifier) {
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    LaunchedEffect(vm) { vm.toasts.collect(toast) }

    val scope = if (vm.query.isNotEmpty()) "全部 ${vm.total} 条匹配「${vm.query}」的消息" else "全部 ${vm.total} 条消息"
    fun deleteToTrash(ids: Collection<Long>?) {
        val run = { vm.runBatch("delete", ids) { "已将 $it 条消息移到回收站，${vm.retentionDays} 天内可恢复" } }
        if (ids == null && vm.allMatching) confirm = Confirm("移到回收站", "确定将${scope}移到回收站？", "删除", run) else run()
    }
    fun restore(ids: Collection<Long>?) = vm.runBatch("restore", ids) { "已恢复 $it 条消息" }
    fun purge(ids: Collection<Long>?, count: Int) {
        val what = if (ids == null && vm.allMatching) scope else " $count 条消息"
        confirm = Confirm("永久删除", "确定永久删除${what}？此操作无法撤销。", "永久删除") {
            vm.runBatch("purge", ids) { "已永久删除 $it 条消息" }
        }
    }

    Column(modifier) {
        TopAppBar(
            title = {
                Column {
                    Text(if (vm.trash) "回收站" else "消息")
                    Text("${vm.total} 条", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            actions = {
                if (vm.total > 0) {
                    if (vm.selecting) IconButton(onClick = vm::stopSelecting) { Icon(Icons.Filled.Close, "完成") }
                    else IconButton(onClick = { vm.startSelecting() }) { Icon(Icons.Filled.Checklist, "多选") }
                }
                if (vm.trash && vm.total > 0 && !vm.selecting) {
                    IconButton(enabled = !vm.busy, onClick = {
                        confirm = Confirm("清空回收站", "回收站里的全部消息将被永久删除，无法撤销。", "清空", vm::emptyTrash)
                    }) { Icon(Icons.Filled.DeleteSweep, "清空回收站", tint = MaterialTheme.colorScheme.error) }
                }
                IconButton(onClick = vm::load) { Icon(Icons.Filled.Refresh, "刷新") }
            },
        )

        OutlinedTextField(
            value = vm.queryInput,
            onValueChange = vm::onQueryChange,
            placeholder = { Text(if (vm.trash) "搜索回收站" else "搜索消息") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (vm.queryInput.isNotEmpty()) IconButton(onClick = { vm.onQueryChange("") }) { Icon(Icons.Filled.Close, "清除") }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )

        if (vm.trash) {
            Text(
                "回收站中的消息会在删除 ${vm.retentionDays} 天后自动彻底删除",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
        }

        if (vm.selecting && vm.items.isNotEmpty()) SelectionBar(vm, scope, onDelete = { deleteToTrash(null) },
            onRestore = { restore(null) }, onPurge = { purge(null, vm.selectedCount) })

        PullToRefreshBox(isRefreshing = vm.loading && vm.items.isNotEmpty(), onRefresh = vm::load, modifier = Modifier.weight(1f)) {
            if (vm.items.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        when {
                            vm.loading -> "加载中…"
                            vm.query.isNotEmpty() -> "找不到任何猫鸣记录"
                            vm.trash -> "回收站是空的"
                            else -> "暂无任何消息记录"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(vm.items, key = { it.id }) { msg ->
                        MessageCard(
                            msg = msg,
                            trash = vm.trash,
                            retentionDays = vm.retentionDays,
                            selecting = vm.selecting,
                            checked = vm.allMatching || msg.id in vm.selected,
                            busy = vm.busy,
                            onToggle = { vm.toggle(msg.id) },
                            onLongPress = { if (!vm.selecting) vm.startSelecting(msg.id) },
                            onDelete = { deleteToTrash(listOf(msg.id)) },
                            onRestore = { restore(listOf(msg.id)) },
                            onPurge = { purge(listOf(msg.id), 1) },
                        )
                    }
                    item(key = "footer") {
                        Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                            if (vm.hasMore) {
                                LaunchedEffect(vm.items.size) { vm.loadMore() } // 滚到底自动加载下一页
                                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                            } else {
                                Text(
                                    if (vm.trash) "没有更多了" else "这里的猫咪只有这么多了",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    confirm?.let { c -> ConfirmDialog(c.title, c.text, c.label, c.action) { confirm = null } }
}

@Composable
private fun SelectionBar(vm: MessagesViewModel, scope: String, onDelete: () -> Unit, onRestore: () -> Unit, onPurge: () -> Unit) {
    Surface(
        tonalElevation = 2.dp, shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val icon = when {
                    vm.allLoadedSelected || vm.allMatching -> Icons.Filled.CheckBox
                    vm.selected.isNotEmpty() -> Icons.Filled.IndeterminateCheckBox
                    else -> Icons.Filled.CheckBoxOutlineBlank
                }
                TextButton(onClick = vm::toggleAllLoaded) {
                    Icon(icon, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (vm.hasMore) "全选已加载" else "全选")
                }
                Text("已选 ${vm.selectedCount} 条", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                val enabled = !vm.busy && vm.selectedCount > 0
                if (vm.trash) {
                    IconButton(enabled = enabled, onClick = onRestore) { Icon(Icons.Filled.Restore, "恢复") }
                    IconButton(enabled = enabled, onClick = onPurge) { Icon(Icons.Filled.DeleteForever, "永久删除", tint = if (enabled) MaterialTheme.colorScheme.error else Color.Unspecified) }
                } else {
                    IconButton(enabled = enabled, onClick = onDelete) { Icon(Icons.Filled.Delete, "删除", tint = if (enabled) MaterialTheme.colorScheme.error else Color.Unspecified) }
                }
            }
            if (vm.allLoadedSelected && vm.hasMore && !vm.allMatching) {
                TextButton(onClick = vm::selectAllMatching) { Text("选择$scope", style = MaterialTheme.typography.bodySmall) }
            }
            if (vm.allMatching) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("已选择$scope", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 12.dp).weight(1f))
                    TextButton(onClick = vm::clearSelection) { Text("取消选择", style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageCard(
    msg: Message,
    trash: Boolean,
    retentionDays: Int,
    selecting: Boolean,
    checked: Boolean,
    busy: Boolean,
    onToggle: () -> Unit,
    onLongPress: () -> Unit,
    onDelete: () -> Unit,
    onRestore: () -> Unit,
    onPurge: () -> Unit,
) {
    val code = remember(msg.id) { OtpExtractor.extract(msg.body, msg.title, msg.subtitle) }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(if (selecting && checked) 2.dp else 1.dp,
            if (selecting && checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().combinedClickable(
            onClick = { if (selecting) onToggle() },
            onLongClick = onLongPress,
        ),
    ) {
        Row(Modifier.padding(16.dp)) {
            if (selecting) {
                Icon(
                    if (checked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank, null,
                    tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(end = 12.dp).size(22.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        msg.title?.takeIf { it.isNotBlank() } ?: "无标题",
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(formatServerTime(msg.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (!selecting) {
                        if (trash) {
                            SmallIcon(Icons.Filled.Restore, "恢复", enabled = !busy, onClick = onRestore)
                            SmallIcon(Icons.Filled.DeleteForever, "永久删除", enabled = !busy, onClick = onPurge)
                        } else {
                            SmallIcon(Icons.Filled.Delete, "删除", enabled = !busy, onClick = onDelete)
                        }
                    }
                }
                msg.subtitle?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!msg.body.isNullOrEmpty()) {
                    Text(
                        msg.body,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 8.dp).fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                    )
                }
                code?.let { CodeBadge(it) }
                if (trash) {
                    parseServerTime(msg.deletedAt)?.let { deleted ->
                        val left = (retentionDays - Duration.between(deleted, LocalDateTime.now()).toDays()).coerceAtLeast(0)
                        Text(
                            "删除于 ${formatServerTime(msg.deletedAt)} · $left 天后彻底删除",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(enabled = enabled, onClick = onClick, modifier = Modifier.size(32.dp)) {
        Icon(icon, label, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 验证码识别结果 + 复制按钮，复制后短暂显示 ✅。 */
@Composable
private fun CodeBadge(code: String) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2000)
            copied = false
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 8.dp)
            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(14.dp))
            .padding(start = 12.dp, end = 4.dp),
    ) {
        Icon(Icons.Filled.Key, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        Text("验证码", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp))
        Text(code, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 2.sp,
            color = MaterialTheme.colorScheme.onPrimaryContainer)
        IconButton(onClick = { copyCode(context, code); copied = true }) {
            if (copied) Icon(Icons.Filled.Check, "已复制", tint = Color(0xFF16A34A))
            else Icon(Icons.Filled.ContentCopy, "复制验证码", tint = MaterialTheme.colorScheme.primary)
        }
    }
}
