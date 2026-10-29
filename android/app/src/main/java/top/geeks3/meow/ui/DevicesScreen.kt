package top.geeks3.meow.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import kotlinx.coroutines.launch
import top.geeks3.meow.data.Device

/** 与后端一致：按「第几个地址」命名，重名时顺延。 */
private fun defaultNote(devices: List<Device>): String {
    val taken = devices.mapNotNull { it.note }.toSet()
    var n = devices.size + 1
    while ("设备 $n" in taken) n++
    return "设备 $n"
}

@Composable
fun DevicesScreen(vm: AppViewModel, toast: (String) -> Unit, modifier: Modifier) {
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

    Column(modifier.imePadding()) {
        TopAppBar(
            title = { Text("设备分发") },
            actions = { IconButton(onClick = { run({ vm.refreshDevices() }) }) { Icon(Icons.Filled.Refresh, "刷新") } },
        )
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Card(shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("绑定下级 Bark 地址", fontWeight = FontWeight.Bold)
                        Text(
                            "推送会同时转发到这里绑定的 Bark 地址（iOS 设备）。本机 App 通过长连接接收推送，不需要在这里绑定。",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Field(url, { url = it; error = null }, "Bark 地址", placeholder = "https://api.day.app/...", keyboardType = KeyboardType.Uri)
                        Field(note, { note = it.take(64) }, "备注（可选）", placeholder = "留空为「${defaultNote(vm.devices)}」")
                        ErrorText(error)
                        Button(
                            enabled = !busy,
                            onClick = {
                                if (url.isBlank()) error = "请填写 Bark 地址"
                                else run({ vm.addDevice(url, note) }) { url = ""; note = "" }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("绑定") }
                    }
                }
            }
            items(vm.devices, key = { it.id }) { d ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(d.note ?: "设备 ${d.id}", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false))
                                AssistChip(onClick = {}, label = { Text("ID: ${d.id}", style = MaterialTheme.typography.labelSmall) })
                            }
                            Text(d.url, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { editing = d }) { Icon(Icons.Filled.Edit, "修改备注") }
                        IconButton(onClick = { deleting = d }) { Icon(Icons.Filled.Delete, "删除", tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
            if (vm.devices.isEmpty()) item {
                Text("还没有绑定任何 Bark 地址", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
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
            Field(value, { value = it.take(64) }, "备注", placeholder = "留空恢复默认备注")
        }
    }
    deleting?.let { d ->
        ConfirmDialog("删除设备", "确定删除「${d.note ?: d.url}」？之后的推送不会再转发到这个地址。", "删除",
            onConfirm = { run({ vm.deleteDevice(d.id) }) }, onDismiss = { deleting = null })
    }
}
