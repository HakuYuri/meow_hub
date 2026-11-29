package top.geeks3.meow.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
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
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.delay
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import top.geeks3.meow.data.Message
import top.geeks3.meow.data.formatServerTime
import top.geeks3.meow.data.parseServerTime
import top.geeks3.meow.otp.OtpExtractor
import top.geeks3.meow.push.copyCode
import top.geeks3.meow.ui.glass.GlassField
import top.geeks3.meow.ui.glass.GlassIconButton
import top.geeks3.meow.ui.glass.LiquidButton
import top.geeks3.meow.ui.glass.LocalBackdrop
import top.geeks3.meow.ui.glass.LocalGlassColors
import top.geeks3.meow.ui.glass.TextLink
import top.geeks3.meow.ui.glass.glass
import top.geeks3.meow.ui.glass.card
import top.geeks3.meow.ui.glass.PlainIconButton
import com.kyant.shapes.Capsule
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.height
import top.geeks3.meow.ui.glass.inset
import java.time.Duration
import java.time.LocalDateTime

private data class Confirm(val title: String, val text: String, val label: String, val action: () -> Unit)

@Composable
fun MessagesScreen(vm: MessagesViewModel, toast: (String) -> Unit, modifier: Modifier) {
    val c = LocalGlassColors.current
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    LaunchedEffect(vm) { vm.toasts.collect(toast) }
    BackHandler(enabled = vm.selecting, onBack = vm::stopSelecting)

    val scope = if (vm.query.isNotEmpty()) "全部 ${vm.total} 条匹配「${vm.query}」的消息" else "全部 ${vm.total} 条消息"
    fun deleteToTrash(ids: Collection<Long>?) {
        val run = { vm.runBatch("delete", ids) { "已移到回收站 $it 条，${vm.retentionDays} 天内可以恢复" } }
        if (ids == null && vm.allMatching) confirm = Confirm("移到回收站", "要把${scope}移到回收站吗？", "删除", run) else run()
    }
    fun restore(ids: Collection<Long>?) = vm.runBatch("restore", ids) { "已恢复 $it 条消息" }
    fun purge(ids: Collection<Long>?, count: Int) {
        val what = if (ids == null && vm.allMatching) scope else " $count 条消息"
        confirm = Confirm("永久删除", "要永久删除${what}吗？删除后无法恢复。", "永久删除") {
            vm.runBatch("purge", ids) { "已永久删除 $it 条消息" }
        }
    }

    GlassPage(
        title = if (vm.trash) "回收站" else "消息",
        subtitle = if (vm.trash) "${vm.total} 条 · 删除 ${vm.retentionDays} 天后自动清除" else "${vm.total} 条",
        modifier = modifier,
        actions = {
            if (vm.total > 0) {
                if (vm.selecting) GlassIconButton(Icons.Filled.Close, "完成", vm::stopSelecting)
                else GlassIconButton(Icons.Filled.Checklist, "多选", { vm.startSelecting() })
            }
            if (vm.trash && vm.total > 0 && !vm.selecting) {
                GlassIconButton(Icons.Filled.DeleteSweep, "清空回收站", {
                    confirm = Confirm("清空回收站", "回收站里的全部消息都会被永久删除，无法恢复。", "清空", vm::emptyTrash)
                }, enabled = !vm.busy, iconTint = c.danger)
            }
            GlassIconButton(Icons.Filled.Refresh, "刷新", vm::load)
        },
        header = {
            GlassField(
                vm.queryInput, vm::onQueryChange, if (vm.trash) "搜索回收站" else "搜索消息",
                capsule = true,
                leading = { Icon(Icons.Filled.Search, null, Modifier.size(18.dp), tint = c.secondary) },
                trailing = if (vm.queryInput.isNotEmpty()) ({
                    Icon(Icons.Filled.Close, "清除", Modifier.size(18.dp).clickable { vm.onQueryChange("") }, tint = c.secondary)
                }) else null,
            )
        },
        floating = { bottomInset ->
            AnimatedVisibility(
                vm.selecting && vm.items.isNotEmpty(),
                Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset + 8.dp, start = 16.dp, end = 16.dp),
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
            ) {
                SelectionBar(vm, scope, onDelete = { deleteToTrash(null) }, onRestore = { restore(null) },
                    onPurge = { purge(null, vm.selectedCount) })
            }
        },
    ) { padding ->
        val refreshState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = vm.loading && vm.items.isNotEmpty(),
            onRefresh = vm::load,
            state = refreshState,
            modifier = Modifier.fillMaxSize(),
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = refreshState,
                    isRefreshing = vm.loading && vm.items.isNotEmpty(),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = padding.calculateTopPadding()),
                )
            },
        ) {
            if (vm.items.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Text(
                        when {
                            vm.loading -> "加载中…"
                            vm.query.isNotEmpty() -> "没有找到相关消息"
                            vm.trash -> "回收站是空的"
                            else -> "还没有消息"
                        },
                        color = c.secondary,
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(),
                        bottom = padding.calculateBottomPadding() + if (vm.selecting) 84.dp else 0.dp),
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
                        Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                            if (vm.hasMore) {
                                LaunchedEffect(vm.items.size) { vm.loadMore() } // 滚到底自动加载下一页
                                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = c.secondary)
                            } else {
                                Text(if (vm.trash) "没有更多了" else "这里的猫咪只有这么多了", fontSize = 12.sp, color = c.secondary)
                            }
                        }
                    }
                }
            }
        }
    }

    confirm?.let { cf -> ConfirmDialog(cf.title, cf.text, cf.label, cf.action, onDismiss = { confirm = null }) }
}

@Composable
private fun SelectionBar(vm: MessagesViewModel, scope: String, onDelete: () -> Unit, onRestore: () -> Unit, onPurge: () -> Unit) {
    val c = LocalGlassColors.current
    Column(
        Modifier.fillMaxWidth()
            .glass(LocalBackdrop.current, RoundedRectangle(28.dp), c.surfaceStrong, blurRadius = 20.dp, refraction = 20.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val all = vm.allLoadedSelected || vm.allMatching
            LiquidButton(vm::toggleAllLoaded, height = 40.dp, horizontalPadding = 12.dp) {
                Icon(if (all) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null, Modifier.size(18.dp),
                    tint = if (all) c.accent else c.secondary)
                Text(if (vm.hasMore) "全选已加载" else "全选", fontSize = 14.sp)
            }
            Text("已选 ${vm.selectedCount} 条", fontSize = 14.sp, color = c.secondary, modifier = Modifier.weight(1f))
            val enabled = !vm.busy && vm.selectedCount > 0
            if (vm.trash) {
                GlassIconButton(Icons.Filled.Restore, "恢复", onRestore, enabled = enabled, size = 40.dp, iconTint = c.accent)
                GlassIconButton(Icons.Filled.DeleteForever, "永久删除", onPurge, enabled = enabled, size = 40.dp, iconTint = c.danger)
            } else {
                GlassIconButton(Icons.Filled.Delete, "删除", onDelete, enabled = enabled, size = 40.dp, iconTint = c.danger)
            }
        }
        if (vm.allLoadedSelected && vm.hasMore && !vm.allMatching) {
            TextLink("选择$scope", vm::selectAllMatching)
        }
        if (vm.allMatching) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("已选择$scope", fontSize = 13.sp, color = c.secondary, modifier = Modifier.weight(1f).padding(start = 4.dp))
                TextLink("取消选择", vm::clearSelection)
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
    val c = LocalGlassColors.current
    val code = remember(msg.id) { OtpExtractor.extract(msg.body, msg.title, msg.subtitle) }
    val highlighted = selecting && checked
    Row(
        Modifier.fillMaxWidth()
            .card(22.dp, if (highlighted) c.accent.copy(alpha = if (c.dark) 0.22f else 0.08f).compositeOver(c.card) else Color.Unspecified)
            .combinedClickable(onClick = { if (selecting) onToggle() }, onLongClick = onLongPress)
            .padding(16.dp),
    ) {
        if (selecting) {
            Icon(
                if (checked) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null,
                tint = if (checked) c.accent else c.secondary,
                modifier = Modifier.padding(end = 12.dp).size(22.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            // 标题区：图标（若有）在左，标题 / 副标题在右；正文等放在下方，占满整张卡片的宽度
            Row(verticalAlignment = Alignment.CenterVertically) {
            msg.icon?.let { MessageIcon(it) }
            Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    msg.title?.takeIf { it.isNotBlank() } ?: "无标题",
                    fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                )
                Text(formatServerTime(msg.createdAt), fontSize = 12.sp, color = c.secondary)
                if (!selecting) {
                    Box(Modifier.size(8.dp))
                    if (trash) {
                        PlainIconButton(Icons.Filled.Restore, "恢复", onRestore, enabled = !busy, size = 32.dp, iconTint = c.accent)
                        Box(Modifier.size(6.dp))
                        PlainIconButton(Icons.Filled.DeleteForever, "永久删除", onPurge, enabled = !busy, size = 32.dp, iconTint = c.danger)
                    } else {
                        PlainIconButton(Icons.Filled.Delete, "删除", onDelete, enabled = !busy, size = 32.dp, iconTint = c.secondary)
                    }
                }
            }
            msg.subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(it, fontSize = 13.sp, color = c.secondary, modifier = Modifier.padding(top = 2.dp))
            }
            }
            }
            if (!msg.body.isNullOrEmpty()) {
                Text(
                    msg.body, fontSize = 15.sp, lineHeight = 22.sp, color = c.text,
                    modifier = Modifier.padding(top = 10.dp).fillMaxWidth().inset(c.inset).padding(12.dp),
                )
            }
            if (code != null) Box(Modifier.padding(top = 10.dp)) { CodeBadge(code) }
            if (trash) {
                parseServerTime(msg.deletedAt)?.let { deleted ->
                    val left = (retentionDays - Duration.between(deleted, LocalDateTime.now()).toDays()).coerceAtLeast(0)
                    Text("${formatServerTime(msg.deletedAt)} 删除 · $left 天后自动清除", fontSize = 12.sp, color = c.secondary,
                        modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

/** 消息图标（Bark 的 icon 参数）；加载失败时隐藏，回到纯文字样式。 */
@Composable
private fun MessageIcon(url: String) {
    val c = LocalGlassColors.current
    var failed by remember(url) { mutableStateOf(false) }
    if (failed) return
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        onError = { failed = true },
        modifier = Modifier.padding(end = 10.dp).size(32.dp).clip(RoundedRectangle(9.dp)).background(c.inset),
    )
}

/** 验证码胶囊：点按复制，复制后短暂显示 ✅。 */
@Composable
private fun CodeBadge(code: String) {
    val c = LocalGlassColors.current
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2000)
            copied = false
        }
    }
    Row(
        Modifier.clip(Capsule()).background(c.accent).clickable { copyCode(context, code); copied = true }
            .height(38.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Filled.Key, null, Modifier.size(16.dp), tint = Color.White)
        Text(code, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 17.sp, letterSpacing = 2.sp, color = Color.White)
        if (copied) Icon(Icons.Filled.Check, "已复制", Modifier.size(18.dp), tint = Color.White)
        else Icon(Icons.Filled.ContentCopy, "复制验证码", Modifier.size(16.dp), tint = Color.White)
    }
}
