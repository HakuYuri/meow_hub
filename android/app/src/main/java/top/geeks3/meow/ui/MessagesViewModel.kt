package top.geeks3.meow.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import top.geeks3.meow.data.Message
import top.geeks3.meow.push.PushService

private const val PAGE_SIZE = 20

/** 消息流（trash=false）与回收站（trash=true）共用：服务端搜索、分页、多选与批量操作。 */
class MessagesViewModel(private val app: AppViewModel, val trash: Boolean) : ViewModel() {
    var items by mutableStateOf<List<Message>>(emptyList())
        private set
    var total by mutableIntStateOf(0)
        private set
    var retentionDays by mutableIntStateOf(30)
        private set
    var queryInput by mutableStateOf("")
        private set
    var query by mutableStateOf("")
        private set
    var loading by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var selecting by mutableStateOf(false)
        private set
    var selected by mutableStateOf<Set<Long>>(emptySet())
        private set
    var allMatching by mutableStateOf(false)
        private set

    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toasts: SharedFlow<String> = _toasts

    private var limit = PAGE_SIZE
    private var loadJob: Job? = null
    private var searchJob: Job? = null

    val hasMore get() = items.size < total
    val selectedCount get() = if (allMatching) total else selected.size
    val allLoadedSelected get() = items.isNotEmpty() && items.all { it.id in selected }

    init {
        load()
        if (!trash) viewModelScope.launch {
            // 长连接收到的新消息实时插到列表顶部
            PushService.incoming.collect { msg ->
                if (msg.matches(query) && items.none { it.id == msg.id }) {
                    items = listOf(msg) + items
                    total += 1
                    limit = maxOf(limit, items.size)
                }
            }
        }
    }

    fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            loading = true
            try {
                val list = app.call { api, s -> api.messages(s, limit, query, trash) }
                val count = app.call { api, s -> api.count(s, query, trash) }
                items = list
                total = count.count
                retentionDays = count.retentionDays
                selected = selected.intersect(list.map { it.id }.toSet())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _toasts.tryEmit(e.message ?: "加载失败")
            } finally {
                loading = false
            }
        }
    }

    fun loadMore() {
        if (loading || !hasMore) return
        limit += PAGE_SIZE
        load()
    }

    fun onQueryChange(value: String) {
        queryInput = value
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(300) // 输入停顿后再搜索
            if (value.trim() != query) {
                query = value.trim()
                limit = PAGE_SIZE
                clearSelection()
                load()
            }
        }
    }

    fun clearSelection() {
        selected = emptySet()
        allMatching = false
    }

    fun startSelecting(firstId: Long? = null) {
        selecting = true
        firstId?.let { selected = setOf(it) }
    }

    fun stopSelecting() {
        selecting = false
        clearSelection()
    }

    fun toggle(id: Long) {
        allMatching = false
        selected = if (id in selected) selected - id else selected + id
    }

    fun toggleAllLoaded() {
        if (allLoadedSelected || allMatching) clearSelection() else selected = items.map { it.id }.toSet()
    }

    fun selectAllMatching() {
        allMatching = true
    }

    /** ids 为 null 时作用于当前选择（含「全部匹配」）。 */
    fun runBatch(action: String, ids: Collection<Long>? = null, describe: (Int) -> String) {
        val targetIds = ids ?: if (allMatching) null else selected
        val q = query
        viewModelScope.launch {
            busy = true
            try {
                val n = app.call { api, s -> api.batch(s, action, targetIds, q) }
                _toasts.tryEmit(describe(n))
                clearSelection()
                if (selecting && total - n <= 0) selecting = false
                load()
            } catch (e: Exception) {
                _toasts.tryEmit(e.message ?: "操作失败")
            } finally {
                busy = false
            }
        }
    }

    /** 清空回收站：作用于回收站全部消息，忽略搜索条件。 */
    fun emptyTrash() {
        viewModelScope.launch {
            busy = true
            try {
                val n = app.call { api, s -> api.batch(s, "purge", null, null) }
                _toasts.tryEmit("已清空回收站，共永久删除 $n 条消息")
                stopSelecting()
                load()
            } catch (e: Exception) {
                _toasts.tryEmit(e.message ?: "操作失败")
            } finally {
                busy = false
            }
        }
    }
}
