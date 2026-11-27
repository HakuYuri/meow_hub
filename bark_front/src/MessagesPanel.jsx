import React, { useState, useEffect, useLayoutEffect, useCallback, useRef } from 'react';
import {
  Search,
  RefreshCcw,
  ChevronDown,
  ChevronUp,
  Info,
  Trash2,
  RotateCcw,
  CheckSquare,
  Square,
  MinusSquare,
  X,
  Copy,
  Check,
  KeyRound,
  Inbox
} from 'lucide-react';
import { extractCode } from './otp';
import { Notice, EmptyState } from './ui';

const PAGE_SIZE = 20;
const DAY_MS = 24 * 60 * 60 * 1000;
const DEFAULT_ICON = 'https://day.app/assets/images/avatar.jpg';

const copyText = async (text) => {
  try {
    await navigator.clipboard.writeText(text);
  } catch {
    // 非安全上下文或旧浏览器的兜底
    const el = document.createElement('textarea');
    el.value = text;
    document.body.appendChild(el);
    el.select();
    document.execCommand('copy');
    document.body.removeChild(el);
  }
};

function CodeBadge({ code }) {
  const [copied, setCopied] = useState(false);
  const handleCopy = async (e) => {
    e.stopPropagation();
    await copyText(code);
    setCopied(true);
    setTimeout(() => setCopied(false), 2000);
  };
  return (
    <div className="mt-3 inline-flex items-center gap-2.5 rounded-xl bg-indigo-50/70 border border-indigo-100 pl-3 pr-1 py-1 max-w-full">
      <KeyRound size={15} className="text-indigo-500 flex-shrink-0" />
      <span className="text-xs text-indigo-600 font-medium">验证码</span>
      <span className="font-mono text-base font-semibold tracking-[0.2em] text-slate-900 select-all">{code}</span>
      <button onClick={handleCopy} className={`inline-flex items-center justify-center w-8 h-8 rounded-lg transition ${copied ? 'text-emerald-600' : 'text-indigo-600 hover:bg-indigo-100'}`} title={copied ? '已复制' : '复制验证码'}>
        {copied ? <Check size={16} /> : <Copy size={16} />}
      </button>
    </div>
  );
}

// 正文超过 lines 行时折叠，可展开；lines 为 0 表示不折叠
function MessageBody({ text, lines }) {
  const ref = useRef(null);
  const [expanded, setExpanded] = useState(false);
  const [overflows, setOverflows] = useState(false);
  const clamped = lines > 0 && !expanded;

  useLayoutEffect(() => {
    const el = ref.current;
    if (!el) return;
    const check = () => {
      if (lines <= 0) setOverflows(false);
      else if (!expanded) setOverflows(el.scrollHeight > el.clientHeight + 1);
    };
    check();
    const ro = new ResizeObserver(check);
    ro.observe(el);
    return () => ro.disconnect();
  }, [text, lines, expanded]);

  const toggle = (e) => {
    e.stopPropagation(); // 多选模式下不触发选中
    setExpanded(v => !v);
  };

  return (
    <>
      <p
        ref={ref}
        className="text-sm text-slate-600 leading-relaxed mt-1.5 whitespace-pre-wrap break-words"
        style={clamped ? { display: '-webkit-box', WebkitBoxOrient: 'vertical', WebkitLineClamp: lines, overflow: 'hidden' } : undefined}
      >
        {text}
      </p>
      {overflows && (
        <div>
          <button onClick={toggle} className="mt-1 inline-flex items-center gap-0.5 text-xs font-medium text-indigo-600 hover:text-indigo-500">
            {expanded ? <>收起 <ChevronUp size={14} /></> : <>展开全文 <ChevronDown size={14} /></>}
          </button>
        </div>
      )}
    </>
  );
}

// 消息流（mode="inbox"）与回收站（mode="trash"）共用的列表：服务端搜索、多选、批量操作
export default function MessagesPanel({ apiBase, user, mode, refreshKey, onAuthFail, collapseLines = 0 }) {
  const isTrash = mode === 'trash';
  const [messages, setMessages] = useState([]);
  const [limit, setLimit] = useState(PAGE_SIZE);
  const [total, setTotal] = useState(0);
  const [retentionDays, setRetentionDays] = useState(30);
  const [searchInput, setSearchInput] = useState('');
  const [query, setQuery] = useState('');
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [selecting, setSelecting] = useState(false);
  const [selected, setSelected] = useState(() => new Set());
  const [allMatching, setAllMatching] = useState(false);
  const [notice, setNotice] = useState({ type: '', text: '' });

  // 父组件每次渲染都会传入新的回调，用 ref 保存，避免触发重新加载
  const onAuthFailRef = useRef(onAuthFail);
  useEffect(() => { onAuthFailRef.current = onAuthFail; }, [onAuthFail]);

  const post = useCallback(async (path, body) => {
    const res = await fetch(`${apiBase}${path}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ token: user.token, password: user.password, ...body })
    });
    if (res.status === 401) {
      onAuthFailRef.current();
      throw new Error('unauthorized');
    }
    if (!res.ok) {
      let detail = '操作失败';
      try {
        const data = await res.json();
        if (typeof data.detail === 'string') detail = data.detail;
      } catch { /* 非 JSON 响应 */ }
      throw new Error(detail);
    }
    return res.json();
  }, [apiBase, user]);

  const clearSelection = () => {
    setSelected(new Set());
    setAllMatching(false);
  };

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const [list, count] = await Promise.all([
        post('/messages', { limit, q: query, trash: isTrash }),
        post('/messages/count', { q: query, trash: isTrash })
      ]);
      setMessages(list || []);
      setTotal(count.count);
      if (count.retention_days) setRetentionDays(count.retention_days);
    } catch (err) {
      if (err.message !== 'unauthorized') setNotice({ type: 'error', text: err.message });
    } finally {
      setLoading(false);
    }
  }, [post, limit, query, isTrash]);

  useEffect(() => { load(); }, [load, refreshKey]);

  // 输入停顿 300ms 后再搜索，并重置分页与选择
  useEffect(() => {
    const t = setTimeout(() => {
      if (searchInput.trim() !== query) {
        setQuery(searchInput.trim());
        setLimit(PAGE_SIZE);
        clearSelection();
      }
    }, 300);
    return () => clearTimeout(t);
  }, [searchInput, query]);

  const loadedIds = messages.map(m => m.id);
  const selectedCount = allMatching ? total : selected.size;
  const allLoadedSelected = loadedIds.length > 0 && loadedIds.every(id => selected.has(id));
  const someSelected = selected.size > 0 && !allLoadedSelected;

  const toggleOne = (id) => {
    setAllMatching(false);
    setSelected(prev => {
      const next = new Set(prev);
      if (next.has(id)) next.delete(id); else next.add(id);
      return next;
    });
  };

  const toggleAllLoaded = () => {
    if (allLoadedSelected || allMatching) clearSelection();
    else setSelected(new Set(loadedIds));
  };

  const exitSelecting = () => {
    setSelecting(false);
    clearSelection();
  };

  const runBatch = async (path, target, describe) => {
    setBusy(true);
    setNotice({ type: '', text: '' });
    try {
      const data = await post(path, target);
      setNotice({ type: 'success', text: describe(data.count) });
      clearSelection();
      await load();
    } catch (err) {
      if (err.message !== 'unauthorized') setNotice({ type: 'error', text: err.message });
    } finally {
      setBusy(false);
    }
  };

  const selectionTarget = () => (allMatching ? { all_matching: true, q: query } : { ids: [...selected] });
  const scopeText = query ? `全部 ${total} 条包含「${query}」的消息` : `全部 ${total} 条消息`;

  const deleteToTrash = (target) => {
    if (target.all_matching && !window.confirm(`确定把${scopeText}移到回收站吗？`)) return;
    runBatch('/messages/delete', target, n => `已移到回收站（${n} 条），${retentionDays} 天内可以恢复`);
  };

  const restore = (target) => {
    runBatch('/messages/restore', target, n => `已恢复 ${n} 条消息`);
  };

  const purge = (target, count) => {
    if (!window.confirm(`确定永久删除${target.all_matching ? scopeText : `这 ${count} 条消息`}吗？删除后无法恢复。`)) return;
    runBatch('/messages/purge', target, n => `已永久删除 ${n} 条消息`);
  };

  const emptyTrash = () => {
    if (!window.confirm('确定清空回收站吗？里面的消息会被永久删除，无法恢复。')) return;
    runBatch('/messages/purge', { all_matching: true, q: null }, n => `回收站已清空，共删除 ${n} 条消息`);
  };

  const daysLeft = (deletedAt) => {
    const left = Math.ceil((new Date(deletedAt).getTime() + retentionDays * DAY_MS - Date.now()) / DAY_MS);
    return Math.max(left, 0);
  };

  const hasMore = messages.length < total;
  const SelectAllIcon = allLoadedSelected || allMatching ? CheckSquare : someSelected ? MinusSquare : Square;

  const relTime = (value) => {
    const d = new Date(value);
    const diff = Date.now() - d.getTime();
    if (diff < 60 * 1000) return '刚刚';
    if (diff < 60 * 60 * 1000) return `${Math.floor(diff / 60000)} 分钟前`;
    const today = new Date();
    const time = d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
    if (d.toDateString() === today.toDateString()) return time;
    const yesterday = new Date(today.getTime() - DAY_MS);
    if (d.toDateString() === yesterday.toDateString()) return `昨天 ${time}`;
    const date = d.getFullYear() === today.getFullYear()
      ? `${d.getMonth() + 1}月${d.getDate()}日`
      : `${d.getFullYear()}年${d.getMonth() + 1}月${d.getDate()}日`;
    return `${date} ${time}`;
  };

  return (
    <div className="space-y-3 fade-up">
      <div className="flex flex-col sm:flex-row sm:items-center gap-2">
        <div className="relative flex-1">
          <Search size={16} className="absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400" />
          <input
            type="text"
            placeholder={isTrash ? '在回收站中搜索' : '搜索标题或内容'}
            className="input pl-10 pr-9"
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
          />
          {searchInput && (
            <button onClick={() => setSearchInput('')} className="icon-btn absolute right-1.5 top-1/2 -translate-y-1/2" title="清除搜索"><X size={15}/></button>
          )}
        </div>
        <div className="flex items-center gap-1 justify-between sm:justify-end">
          <span className="text-sm text-slate-400 px-2 sm:order-first">{query ? `找到 ${total} 条` : `共 ${total} 条`}</span>
          <div className="flex items-center gap-1">
            {total > 0 && (
              <button onClick={() => (selecting ? exitSelecting() : setSelecting(true))} className={`btn-ghost ${selecting ? 'bg-slate-200/70 text-slate-900' : ''}`}>
                {selecting ? <><X size={16}/> 完成</> : <><CheckSquare size={16}/> 多选</>}
              </button>
            )}
            {isTrash && total > 0 && !selecting && (
              <button onClick={emptyTrash} disabled={busy} className="btn-danger-ghost"><Trash2 size={16}/> 清空</button>
            )}
            <button onClick={load} className="icon-btn w-9 h-9" title="刷新">
              <RefreshCcw size={16} className={loading ? 'animate-spin' : ''} />
            </button>
          </div>
        </div>
      </div>

      {isTrash && (
        <p className="text-xs text-slate-400 flex items-center gap-1.5 px-1"><Info size={13}/> 删除的消息会在回收站保留 {retentionDays} 天，之后自动清除。</p>
      )}

      {notice.text && (
        <div className="relative">
          <Notice type={notice.type} text={notice.text} />
          <button onClick={() => setNotice({ type: '', text: '' })} className="icon-btn absolute right-1.5 top-1.5" title="关闭"><X size={14}/></button>
        </div>
      )}

      {selecting && messages.length > 0 && (
        <div className="sticky top-[7.25rem] z-[5] card px-3 py-2 space-y-1.5">
          <div className="flex flex-wrap items-center gap-2">
            <button onClick={toggleAllLoaded} className="btn-ghost">
              <SelectAllIcon size={16} className={selectedCount > 0 ? 'text-indigo-600' : 'text-slate-400'} />
              全选
            </button>
            <span className="text-sm text-slate-500">已选 <span className="font-semibold text-slate-800">{selectedCount}</span> 条</span>
            <div className="flex-1" />
            {isTrash ? (
              <>
                <button disabled={busy || selectedCount === 0} onClick={() => restore(selectionTarget())} className="btn-ghost text-indigo-600 hover:bg-indigo-50">
                  <RotateCcw size={16}/> 恢复
                </button>
                <button disabled={busy || selectedCount === 0} onClick={() => purge(selectionTarget(), selectedCount)} className="btn-danger-ghost">
                  <Trash2 size={16}/> 永久删除
                </button>
              </>
            ) : (
              <button disabled={busy || selectedCount === 0} onClick={() => deleteToTrash(selectionTarget())} className="btn-danger-ghost">
                <Trash2 size={16}/> 删除
              </button>
            )}
          </div>
          {allLoadedSelected && hasMore && !allMatching && (
            <p className="text-xs text-slate-500 px-3 pb-1">
              已选中列表中的 {selected.size} 条，
              <button onClick={() => setAllMatching(true)} className="text-indigo-600 font-medium hover:underline">选择{scopeText}</button>
            </p>
          )}
          {allMatching && (
            <p className="text-xs text-slate-500 px-3 pb-1">
              已选择{scopeText}，
              <button onClick={clearSelection} className="text-indigo-600 font-medium hover:underline">取消选择</button>
            </p>
          )}
        </div>
      )}

      {messages.length === 0 ? (
        loading ? (
          <div className="space-y-3">
            {[0, 1, 2].map(i => (
              <div key={i} className="card p-4 flex gap-3 animate-pulse">
                <div className="w-10 h-10 rounded-xl bg-slate-100" />
                <div className="flex-1 space-y-2 py-1">
                  <div className="h-3 bg-slate-100 rounded w-1/3" />
                  <div className="h-3 bg-slate-100 rounded w-2/3" />
                </div>
              </div>
            ))}
          </div>
        ) : query ? (
          <EmptyState icon={Search} title="没有找到相关消息" text="换个关键词试试" />
        ) : isTrash ? (
          <EmptyState icon={Trash2} title="回收站是空的" />
        ) : (
          <EmptyState icon={Inbox} title="还没有收到消息" text="把推送地址填到转发应用里，新消息会显示在这里" />
        )
      ) : (
        <>
          <div className="space-y-3">
            {messages.map(msg => {
              const checked = allMatching || selected.has(msg.id);
              const code = extractCode(msg.body, msg.title, msg.subtitle);
              return (
                <article
                  key={msg.id}
                  onClick={selecting ? () => toggleOne(msg.id) : undefined}
                  className={`group card p-4 flex gap-3 transition ${selecting ? 'cursor-pointer select-none' : 'hover:border-slate-300'} ${checked && selecting ? '!border-indigo-400 ring-4 ring-indigo-100' : ''}`}
                >
                  {selecting && (
                    <div className="pt-2.5 flex-shrink-0">
                      {checked ? <CheckSquare size={18} className="text-indigo-600"/> : <Square size={18} className="text-slate-300"/>}
                    </div>
                  )}
                  <img src={msg.params?.icon || DEFAULT_ICON} alt="" className="w-10 h-10 rounded-xl bg-slate-100 object-cover flex-shrink-0" onError={e => { e.target.src = DEFAULT_ICON; }} />
                  <div className="flex-1 min-w-0">
                    <div className="flex items-start gap-2">
                      <div className="flex-1 min-w-0">
                        <h4 className="font-semibold text-slate-900 truncate leading-6">{msg.title || '无标题'}</h4>
                        {msg.subtitle && <p className="text-xs text-slate-500 truncate">{msg.subtitle}</p>}
                      </div>
                      <time className="text-xs text-slate-400 whitespace-nowrap leading-6" title={new Date(msg.created_at).toLocaleString()}>{relTime(msg.created_at)}</time>
                      {!selecting && (
                        <div className="flex items-center -my-1 -mr-1 sm:opacity-0 sm:group-hover:opacity-100 sm:focus-within:opacity-100 transition">
                          {isTrash ? (
                            <>
                              <button onClick={() => restore({ ids: [msg.id] })} disabled={busy} className="icon-btn hover:!text-indigo-600" title="恢复"><RotateCcw size={15}/></button>
                              <button onClick={() => purge({ ids: [msg.id] }, 1)} disabled={busy} className="icon-btn hover:!text-rose-600 hover:!bg-rose-50" title="永久删除"><Trash2 size={15}/></button>
                            </>
                          ) : (
                            <button onClick={() => deleteToTrash({ ids: [msg.id] })} disabled={busy} className="icon-btn hover:!text-rose-600 hover:!bg-rose-50" title="删除"><Trash2 size={15}/></button>
                          )}
                        </div>
                      )}
                    </div>
                    {msg.body && <MessageBody text={msg.body} lines={collapseLines} />}
                    {code && <CodeBadge code={code} />}
                    {isTrash && msg.deleted_at && (
                      <p className="text-xs text-slate-400 mt-2.5 pt-2.5 border-t border-slate-100">
                        {new Date(msg.deleted_at).toLocaleString()} 删除 · {daysLeft(msg.deleted_at)} 天后自动清除
                      </p>
                    )}
                  </div>
                </article>
              );
            })}
          </div>
          {hasMore && (
            <button onClick={() => setLimit(prev => prev + PAGE_SIZE)} disabled={loading} className="btn btn-secondary w-full mt-2">
              {loading ? <RefreshCcw size={16} className="animate-spin" /> : <ChevronDown size={16} />} 加载更多（还剩 {total - messages.length} 条）
            </button>
          )}
          {!hasMore && messages.length > 0 && (
            <p className="text-center py-6 text-xs text-slate-400">已经到底了</p>
          )}
        </>
      )}
    </div>
  );
}
