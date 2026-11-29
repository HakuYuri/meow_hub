package top.geeks3.meow.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import top.geeks3.meow.data.Device
import top.geeks3.meow.ui.glass.ErrorText
import top.geeks3.meow.ui.glass.GlassCard
import top.geeks3.meow.ui.glass.GlassField
import top.geeks3.meow.ui.glass.GlassIconButton
import top.geeks3.meow.ui.glass.PlainIconButton
import top.geeks3.meow.ui.glass.LocalGlassColors
import top.geeks3.meow.ui.glass.PrimaryButton

/** 与后端一致：按「第几个地址」命名，重名时顺延。 */
private fun defaultNote(devices: List<Device>): String {
    val taken = devices.mapNotNull { it.note }.toSet()
    var n = devices.size + 1
    while ("设备 $n" in taken) n++
    return "设备 $n"
}

@Composable
fun DevicesScreen(vm: AppViewModel, toast: (String) -> Unit, modifier: Modifier) {
    val c = LocalGlassColors.current
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Device?>(null) }
    var deleting by remember { mutableStateOf<Device?>(null) }

    fun run(block: suspend () -> Unit, onDone: () -> Unit = {}) {
        scope.launch {
            busy = true
            try {
                block()
                onDone()
            } catch (e: Exception) {
                toast(e.message ?: "操作失败")
            } finally {
                busy = false
            }
        }
    }

    GlassPage(
        title = "设备",
        subtitle = "推送会同时转发到这些 Bark 地址",
        modifier = modifier.imePadding(),
        actions = { GlassIconButton(Icons.Filled.Refresh, "刷新", { run({ vm.refreshDevices() }) }) },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                GlassCard(Modifier.fillMaxWidth(), corner = 28.dp, padding = 18.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("绑定 Bark 地址", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                        Text("本机 App 通过长连接接收推送，不需要在这里绑定。", fontSize = 13.sp, color = c.secondary)
                        GlassField(url, { url = it; error = null }, "https://api.day.app/…", label = "Bark 地址", keyboardType = KeyboardType.Uri)
                        GlassField(note, { note = it.take(64) }, "不填则为「${defaultNote(vm.devices)}」", label = "备注（可选）")
                        ErrorText(error)
                        PrimaryButton("绑定", enabled = !busy, onClick = {
                            if (url.isBlank()) error = "请输入 Bark 地址"
                            else run({ vm.addDevice(url, note) }) { url = ""; note = "" }
                        })
                    }
                }
            }
            items(vm.devices, key = { it.id }) { d ->
                GlassCard(Modifier.fillMaxWidth(), padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(start = 4.dp)) {
                            Text(d.note ?: "设备 ${d.id}", fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(d.url, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = c.secondary,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                        }
                        PlainIconButton(Icons.Filled.Edit, "修改备注", { editing = d }, size = 36.dp)
                        androidx.compose.foundation.layout.Spacer(Modifier.padding(4.dp))
                        PlainIconButton(Icons.Filled.Delete, "删除", { deleting = d }, size = 36.dp, iconTint = c.danger)
                    }
                }
            }
            if (vm.devices.isEmpty()) item {
                Text("还没有绑定 Bark 地址", color = c.secondary, modifier = Modifier.padding(12.dp))
            }
        }
    }

    editing?.let { d ->
        var value by remember(d.id) { mutableStateOf(d.note.orEmpty()) }
        FormDialog(
            title = "修改备注", confirmLabel = "保存", busy = busy, error = null,
            onConfirm = { run({ vm.updateDevice(d.id, value) }) { editing = null } },
            onDismiss = { editing = null },
        ) {
            GlassField(value, { value = it.take(64) }, "留空则恢复默认备注")
        }
    }
    deleting?.let { d ->
        ConfirmDialog("删除设备", "删除「${d.note ?: d.url}」后，推送不会再转发到这个地址。", "删除",
            onConfirm = { run({ vm.deleteDevice(d.id) }) }, onDismiss = { deleting = null })
    }
}
