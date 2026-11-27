import React, { useState, useEffect } from 'react';
import MessagesPanel from './MessagesPanel';
import { Notice, EmptyState } from './ui';
import { getSavedBase, saveBase, fetchServerInfo, normalizeBase } from './server';
import { loadSettings, saveSettings, useCollapseLines, autoCollapseLines, useViewportHeight, COLLAPSE_LINE_OPTIONS } from './settings';
import { 
  Send, 
  ShieldCheck, 
  Key,  
  PlusCircle, 
  Trash2, 
  Copy, 
  LogOut, 
  RefreshCcw,
  MessageSquare,
  Smartphone,
  CheckCircle,
  Download,
  Upload,
  Database,
  Info,
  Lock,
  ArrowLeft,
  Pencil,
  Check,
  X,
  Settings,
  Rows3
} from 'lucide-react';

const USERNAME_RULE = '用户名需为 3–32 位，只能包含字母、数字和 _ . -，并以字母或数字开头';

export default function App() {
  // --- 状态定义 ---
  const [apiBase, setApiBase] = useState(getSavedBase);
  const API_BASE = apiBase;
  // 服务器信息：checking / ok / error；registration 为 open / invite / closed
  const [serverInfo, setServerInfo] = useState({ status: apiBase ? 'checking' : 'error', registration: 'open' });
  const [editingServer, setEditingServer] = useState(!apiBase);
  const [serverInput, setServerInput] = useState(apiBase);
  const [inviteCode, setInviteCode] = useState('');
  const [user, setUser] = useState(() => {
    const saved = localStorage.getItem('meow_user'); 
    return saved ? JSON.parse(saved) : null;
  });
  
  const [newRegUser, setNewRegUser] = useState(null);
  const [activeTab, setActiveTab] = useState('messages'); // 默认显示消息页
  const [devices, setDevices] = useState([]);
  const [messagesRefreshKey, setMessagesRefreshKey] = useState(0); // 递增以通知消息面板重新加载
  const [newDeviceUrl, setNewDeviceUrl] = useState('');
  const [newDeviceNote, setNewDeviceNote] = useState('');
  const [editingDevice, setEditingDevice] = useState(null); // { id, note }
  const [deviceError, setDeviceError] = useState('');
  const [loading, setLoading] = useState(false);
  const [authInput, setAuthInput] = useState({ username: '', password: '', confirmPassword: '' });
  const [authMode, setAuthMode] = useState('login'); // 'login' | 'register'
  const [username, setUsername] = useState('');
  const [loginError, setLoginError] = useState('');
  const [copyTip, setCopyTip] = useState(''); // 复制成功提示文本
  const [dataMessage, setDataMessage] = useState({ type: '', text: '' });
  const [settings, setSettings] = useState(loadSettings);
  const collapseLines = useCollapseLines(settings);
  const viewportHeight = useViewportHeight();
  const updateSettings = (patch) => {
    const next = { ...settings, ...patch };
    setSettings(next);
    saveSettings(next);
  };
  // 找回密码：null = 不在找回流程，'request' = 输入用户名，'confirm' = 输入验证码与新密码
  const [resetStep, setResetStep] = useState(null);
  const [resetInput, setResetInput] = useState({ username: '', code: '', newPassword: '', confirmPassword: '' });
  const [resetNotice, setResetNotice] = useState('');
  const [pwInput, setPwInput] = useState({ current: '', newPassword: '', confirmPassword: '' });
  const [pwMessage, setPwMessage] = useState({ type: '', text: '' });
  const [nameInput, setNameInput] = useState({ newUsername: '', password: '' });
  const [nameMessage, setNameMessage] = useState({ type: '', text: '' });

  useEffect(() => {
    if (!apiBase) return;
    let cancelled = false;
    setServerInfo(info => ({ ...info, status: 'checking' }));
    fetchServerInfo(apiBase)
      .then(info => { if (!cancelled) setServerInfo({ status: 'ok', registration: info.registration || 'open' }); })
      .catch(() => { if (!cancelled) setServerInfo({ status: 'error', registration: 'open' }); });
    return () => { cancelled = true; };
  }, [apiBase]);

  // --- 辅助功能 ---
  const copyToClipboard = (text, type = "") => {
    const el = document.createElement('textarea');
    el.value = text;
    document.body.appendChild(el);
    el.select();
    document.execCommand('copy');
    document.body.removeChild(el);
    
    setCopyTip(type);
    setTimeout(() => setCopyTip(''), 2000);
  };

  // --- API 调用 ---
  
  const handleRegister = async (e) => {
    e.preventDefault();
    const username = authInput.username.trim();
    if (!username || !authInput.password) {
      setLoginError('请输入用户名和密码');
      return;
    }
    if (!/^[A-Za-z0-9][A-Za-z0-9_.-]{2,31}$/.test(username)) {
      setLoginError(USERNAME_RULE);
      return;
    }
    const pwError = checkNewPassword(authInput.password, authInput.confirmPassword);
    if (pwError) {
      setLoginError(pwError);
      return;
    }
    setLoading(true);
    setLoginError('');
    try {
      const res = await fetch(`${API_BASE}/register`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username, password: authInput.password, invite_code: inviteCode.trim() || undefined })
      });
      if (!res.ok) {
        setLoginError(await readError(res, '注册失败'));
        return;
      }
      const data = await res.json();
      setNewRegUser({ token: data.token, username: data.username, password: authInput.password });
    } catch {
      setLoginError('网络连接失败，请检查网络后重试');
    } finally {
      setLoading(false);
    }
  };

  const confirmRegistration = () => {
    if (newRegUser) {
      saveUser(newRegUser);
      setNewRegUser(null);
      setAuthInput({ username: '', password: '', confirmPassword: '' });
    }
  };

  const handleLogin = async (e) => {
    e.preventDefault();
    if (!authInput.username.trim() || !authInput.password) {
      setLoginError('请输入用户名和密码');
      return;
    }
    setLoading(true);
    setLoginError('');
    try {
      const res = await fetch(`${API_BASE}/login`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username: authInput.username.trim(), password: authInput.password })
      });
      if (res.ok) {
        const data = await res.json();
        saveUser({ token: data.token, username: data.username, password: authInput.password });
        setAuthInput({ username: '', password: '', confirmPassword: '' });
      } else if (res.status === 401 || res.status === 429) {
        setLoginError(await readError(res, '用户名或密码不正确'));
      } else {
        setLoginError('服务器出了点问题，请稍后再试');
      }
    } catch {
      setLoginError('网络连接失败，请检查网络后重试');
    } finally {
      setLoading(false);
    }
  };

  const readError = async (res, fallback) => {
    try {
      const data = await res.json();
      return typeof data.detail === 'string' ? data.detail : fallback;
    } catch {
      return fallback;
    }
  };

  const checkNewPassword = (newPassword, confirmPassword) => {
    if (newPassword.length < 8 || newPassword.length > 128) return '密码长度需在 8–128 位之间';
    if (newPassword !== confirmPassword) return '两次输入的密码不一致';
    return '';
  };

  const saveUser = (u) => {
    setUser(u);
    localStorage.setItem('meow_user', JSON.stringify(u));
  };

  const openReset = () => {
    setResetStep('request');
    setResetInput({ username: authInput.username, code: '', newPassword: '', confirmPassword: '' });
    setResetNotice('');
    setLoginError('');
  };

  const closeReset = () => {
    setResetStep(null);
    setResetNotice('');
    setLoginError('');
  };

  const handleResetRequest = async (e) => {
    e?.preventDefault();
    if (!resetInput.username.trim()) {
      setLoginError('请输入用户名');
      return;
    }
    setLoading(true);
    setLoginError('');
    try {
      const res = await fetch(`${API_BASE}/password/reset/request`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username: resetInput.username.trim() })
      });
      if (!res.ok) {
        setLoginError(await readError(res, '发送验证码失败'));
        return;
      }
      const data = await res.json();
      setResetNotice(data.message);
      setResetStep('confirm');
    } catch {
      setLoginError('网络连接失败，请检查网络后重试');
    } finally {
      setLoading(false);
    }
  };

  const handleResetConfirm = async (e) => {
    e.preventDefault();
    const pwError = checkNewPassword(resetInput.newPassword, resetInput.confirmPassword);
    if (!resetInput.code.trim()) return setLoginError('请输入验证码');
    if (pwError) return setLoginError(pwError);
    setLoading(true);
    setLoginError('');
    try {
      const name = resetInput.username.trim();
      const res = await fetch(`${API_BASE}/password/reset/confirm`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username: name, code: resetInput.code.trim(), new_password: resetInput.newPassword })
      });
      if (!res.ok) {
        setLoginError(await readError(res, '重置失败'));
        return;
      }
      // 重置后用新密码登录，换取 token
      const loginRes = await fetch(`${API_BASE}/login`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username: name, password: resetInput.newPassword })
      });
      closeReset();
      if (loginRes.ok) {
        const data = await loginRes.json();
        saveUser({ token: data.token, username: data.username, password: resetInput.newPassword });
      } else {
        setLoginError('密码已重置，请用新密码登录');
      }
    } catch {
      setLoginError('网络连接失败，请检查网络后重试');
    } finally {
      setLoading(false);
    }
  };

  const handleChangeUsername = async (e) => {
    e.preventDefault();
    const newUsername = nameInput.newUsername.trim();
    if (!newUsername || !nameInput.password) return setNameMessage({ type: 'error', text: '请输入新用户名和当前密码' });
    if (!/^[A-Za-z0-9][A-Za-z0-9_.-]{2,31}$/.test(newUsername)) {
      return setNameMessage({ type: 'error', text: USERNAME_RULE });
    }
    setLoading(true);
    setNameMessage({ type: '', text: '' });
    try {
      const res = await fetch(`${API_BASE}/account/username`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ token: user.token, password: nameInput.password, new_username: newUsername })
      });
      if (res.status === 401) {
        setNameMessage({ type: 'error', text: '当前密码不正确' });
        return;
      }
      if (!res.ok) {
        setNameMessage({ type: 'error', text: await readError(res, '修改失败') });
        return;
      }
      const data = await res.json();
      saveUser({ ...user, username: data.username });
      setUsername(data.username);
      setNameInput({ newUsername: '', password: '' });
      setNameMessage({ type: 'success', text: `用户名已改为 ${data.username}，下次请用新用户名登录` });
    } catch {
      setNameMessage({ type: 'error', text: '网络连接失败，请检查网络后重试' });
    } finally {
      setLoading(false);
    }
  };

  const handleChangePassword = async (e) => {
    e.preventDefault();
    const pwError = checkNewPassword(pwInput.newPassword, pwInput.confirmPassword);
    if (!pwInput.current) return setPwMessage({ type: 'error', text: '请输入当前密码' });
    if (pwError) return setPwMessage({ type: 'error', text: pwError });
    setLoading(true);
    setPwMessage({ type: '', text: '' });
    try {
      const res = await fetch(`${API_BASE}/password/change`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ token: user.token, password: pwInput.current, new_password: pwInput.newPassword })
      });
      if (res.status === 401) {
        setPwMessage({ type: 'error', text: '当前密码不正确' });
        return;
      }
      if (!res.ok) {
        setPwMessage({ type: 'error', text: await readError(res, '修改失败') });
        return;
      }
      saveUser({ ...user, password: pwInput.newPassword });
      setPwInput({ current: '', newPassword: '', confirmPassword: '' });
      setPwMessage({ type: 'success', text: '密码已更新' });
    } catch {
      setPwMessage({ type: 'error', text: '网络连接失败，请检查网络后重试' });
    } finally {
      setLoading(false);
    }
  };

  const handleLogout = () => {
    setUser(null);
    localStorage.removeItem('meow_user');
    setDevices([]);
    setAuthInput({ username: '', password: '', confirmPassword: '' });
    setAuthMode('login');
    setUsername('');
    setPwInput({ current: '', newPassword: '', confirmPassword: '' });
    setPwMessage({ type: '', text: '' });
    setNameInput({ newUsername: '', password: '' });
    setNameMessage({ type: '', text: '' });
    setDataMessage({ type: '', text: '' });
    setActiveTab('messages');
  };

  const fetchDevices = async () => {
    if (!user) return;
    try {
      const res = await fetch(`${API_BASE}/config`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ token: user.token, password: user.password })
      });
      if (res.status === 401) return handleLogout();
      const data = await res.json();
      setDevices(data.devices || []);
      setUsername(data.username || '');
    } catch (err) {
      console.error("获取设备失败", err);
    }
  };

  // 与后端一致：按「第几个地址」命名，重名时顺延
  const defaultDeviceNote = (notes) => {
    const taken = new Set(notes);
    let n = notes.length + 1;
    while (taken.has(`设备 ${n}`)) n += 1;
    return `设备 ${n}`;
  };

  const addDevice = async () => {
    if (!newDeviceUrl.trim()) return;
    setDeviceError('');
    try {
      const res = await fetch(`${API_BASE}/config/add`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ token: user.token, password: user.password, url: newDeviceUrl.trim(), note: newDeviceNote })
      });
      if (!res.ok) {
        setDeviceError(await readError(res, '添加失败，请稍后再试'));
        return;
      }
      setNewDeviceUrl('');
      setNewDeviceNote('');
      fetchDevices();
    } catch (err) {
      console.error("添加设备失败", err);
      setDeviceError('网络连接失败，请检查网络后重试');
    }
  };

  const saveDeviceNote = async () => {
    if (!editingDevice) return;
    setDeviceError('');
    try {
      const res = await fetch(`${API_BASE}/config/update`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ token: user.token, password: user.password, device_id: editingDevice.id, note: editingDevice.note })
      });
      if (!res.ok) {
        setDeviceError(await readError(res, '备注保存失败，请稍后再试'));
        return;
      }
      setEditingDevice(null);
      fetchDevices();
    } catch (err) {
      console.error("保存备注失败", err);
      setDeviceError('网络连接失败，请检查网络后重试');
    }
  };

  const deleteDevice = async (device) => {
    if (!window.confirm(`确定删除「${device.note || `设备 ${device.id}`}」吗？删除后不再向它转发推送。`)) return;
    const id = device.id;
    try {
      await fetch(`${API_BASE}/config/delete`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ token: user.token, password: user.password, device_id: id })
      });
      fetchDevices();
    } catch (err) {
      console.error("删除设备失败", err);
    }
  };

  const handleExport = async () => {
    setLoading(true);
    setDataMessage({ type: '', text: '' });
    try {
      const res = await fetch(`${API_BASE}/data/export`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ token: user.token, password: user.password })
      });
      if (!res.ok) throw new Error("导出失败");
      const data = await res.json();
      const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `meow-backup-${new Date().toISOString().slice(0, 10)}.json`;
      a.click();
      URL.revokeObjectURL(url);
      setDataMessage({ type: 'success', text: '备份文件已开始下载' });
    } catch {
      setDataMessage({ type: 'error', text: '导出失败，请稍后再试' });
    } finally {
      setLoading(false);
    }
  };

  const handleImport = async (event, mode) => {
    const file = event.target.files[0];
    event.target.value = '';
    if (!file) return;
    if (mode === 'overwrite' && !window.confirm('覆盖导入会清空你现有的设备和消息，确定继续吗？')) return;
    setDataMessage({ type: '', text: '' });
    const reader = new FileReader();
    reader.onload = async (e) => {
      let jsonData;
      try {
        jsonData = JSON.parse(e.target.result);
      } catch {
        setDataMessage({ type: 'error', text: '无法读取这个文件，请选择 Meow 导出的 JSON 备份' });
        return;
      }
      try {
        setLoading(true);
        const res = await fetch(`${API_BASE}/data/import`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ 
            token: user.token, 
            password: user.password, 
            mode: mode, 
            data: jsonData 
          })
        });
        if (!res.ok) throw new Error(await readError(res, '导入失败，请稍后再试'));
        setDataMessage({ type: 'success', text: '导入完成' });
        fetchDevices();
        setMessagesRefreshKey(k => k + 1);
      } catch (err) {
        setDataMessage({ type: 'error', text: err.message === 'Failed to fetch' ? '网络连接失败，请检查网络后重试' : err.message });
      } finally {
        setLoading(false);
      }
    };
    reader.readAsText(file);
  };

  useEffect(() => {
    if (user) {
      fetchDevices();
    }
  }, [user]);


  const clearOnChange = (setter, value, field, clear) => e => { setter({ ...value, [field]: e.target.value }); clear(); };

  if (newRegUser) {
    const regUrl = `${API_BASE}/${newRegUser.token}`;
    return (
      <AuthShell>
        <div className="text-center mb-6">
          <div className="w-14 h-14 rounded-2xl bg-emerald-50 flex items-center justify-center mx-auto mb-4 ring-8 ring-emerald-50/50">
            <CheckCircle className="text-emerald-500 w-7 h-7" />
          </div>
          <h1 className="text-xl font-semibold text-slate-900">注册成功</h1>
          <p className="text-slate-500 text-sm mt-1.5">欢迎，<span className="font-medium text-slate-700">{newRegUser.username}</span>！以后用用户名和密码登录即可。</p>
        </div>
        <div className="rounded-xl bg-slate-50 border border-slate-100 p-4 mb-4">
          <p className="label">你的推送地址</p>
          <div className="flex items-center gap-2">
            <code className="flex-1 min-w-0 truncate text-sm font-mono text-slate-700">{regUrl}</code>
            <CopyButton copied={copyTip === 'reg-url'} onClick={() => copyToClipboard(regUrl, 'reg-url')} />
          </div>
          <p className="text-xs text-slate-400 mt-2 leading-relaxed">在 SMSForwarder 等支持 Bark 协议的应用里填入这个地址，就能把通知推送到 Meow。登录后也能随时查看。</p>
        </div>
        <div className="alert alert-info mb-6">
          <Info size={16} className="flex-shrink-0 mt-0.5" />
          <span>建议进入后先在「设备」里添加你的 Bark 地址，忘记密码时验证码会推送到这些设备上。</span>
        </div>
        <button onClick={confirmRegistration} className="btn btn-primary w-full">开始使用</button>
      </AuthShell>
    );
  }

  if (!user && resetStep) {
    return (
      <AuthShell>
        <button onClick={closeReset} className="btn-ghost -ml-3 mb-4 text-slate-500"><ArrowLeft size={16}/> 返回登录</button>
        <div className="mb-6">
          <h1 className="text-xl font-semibold text-slate-900">找回密码</h1>
          <p className="text-slate-500 text-sm mt-1.5">我们会把验证码推送到这个账号绑定的设备上。</p>
        </div>
        {loginError && <Notice type="error" text={loginError} className="mb-4" />}
        {resetStep === 'request' ? (
          <form onSubmit={handleResetRequest} className="space-y-4">
            <Field label="用户名" hint="早期注册的账号，用户名就是推送 Token">
              <input type="text" autoComplete="username" autoFocus className="input" value={resetInput.username} onChange={clearOnChange(setResetInput, resetInput, 'username', () => setLoginError(''))} />
            </Field>
            <button type="submit" disabled={loading} className="btn btn-primary w-full">
              {loading && <RefreshCcw size={16} className="animate-spin" />} 发送验证码
            </button>
          </form>
        ) : (
          <form onSubmit={handleResetConfirm} className="space-y-4">
            {resetNotice && <Notice type="info" text={resetNotice} />}
            <Field label="验证码">
              <input type="text" inputMode="numeric" autoComplete="one-time-code" autoFocus placeholder="6 位数字" className="input font-mono tracking-widest" value={resetInput.code} onChange={clearOnChange(setResetInput, resetInput, 'code', () => setLoginError(''))} />
            </Field>
            <Field label="新密码">
              <input type="password" autoComplete="new-password" placeholder="至少 8 位" className="input" value={resetInput.newPassword} onChange={clearOnChange(setResetInput, resetInput, 'newPassword', () => setLoginError(''))} />
            </Field>
            <Field label="确认新密码">
              <input type="password" autoComplete="new-password" className="input" value={resetInput.confirmPassword} onChange={clearOnChange(setResetInput, resetInput, 'confirmPassword', () => setLoginError(''))} />
            </Field>
            <button type="submit" disabled={loading} className="btn btn-primary w-full">
              {loading && <RefreshCcw size={16} className="animate-spin" />} 重置密码并登录
            </button>
            <button type="button" disabled={loading} onClick={handleResetRequest} className="w-full text-sm text-slate-500 hover:text-indigo-600 transition">没收到？重新发送</button>
          </form>
        )}
      </AuthShell>
    );
  }

  if (!user) {
    const registrationClosed = serverInfo.status === 'ok' && serverInfo.registration === 'closed';
    const isLogin = authMode === 'login' || registrationClosed;
    const switchMode = (mode) => {
      setAuthMode(mode);
      setLoginError('');
      setAuthInput({ ...authInput, password: '', confirmPassword: '' });
    };
    const onAuth = (field) => clearOnChange(setAuthInput, authInput, field, () => setLoginError(''));
    return (
      <AuthShell>
        <div className="text-center mb-7">
          <Logo className="mx-auto mb-4" size="lg" />
          <h1 className="text-xl font-semibold text-slate-900">Meow</h1>
          <p className="text-slate-500 text-sm mt-1">你的私人通知中转站</p>
        </div>
        <ServerPicker
          apiBase={apiBase}
          info={serverInfo}
          editing={editingServer || !apiBase}
          input={serverInput}
          onInput={setServerInput}
          onEdit={() => { setServerInput(apiBase); setEditingServer(true); }}
          onCancel={apiBase ? () => setEditingServer(false) : null}
          onSave={() => {
            const base = normalizeBase(serverInput);
            if (!/^https?:\/\/\S+$/.test(base)) { setLoginError('服务器地址需以 https:// 或 http:// 开头'); return; }
            setLoginError('');
            setApiBase(saveBase(base));
            setEditingServer(false);
          }}
        />
        {!registrationClosed && <div className="grid grid-cols-2 p-1 rounded-xl bg-slate-100 mb-6">
          {[['login', '登录'], ['register', '注册']].map(([mode, label]) => (
            <button key={mode} type="button" onClick={() => switchMode(mode)} className={`h-9 rounded-lg text-sm font-medium transition ${authMode === mode ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-500 hover:text-slate-700'}`}>{label}</button>
          ))}
        </div>}
        {loginError && <Notice type="error" text={loginError} className="mb-4" />}
        {isLogin ? (
          <form onSubmit={handleLogin} className="space-y-4">
            <Field label="用户名" hint="早期注册的账号，用户名就是推送 Token">
              <input type="text" autoComplete="username" className="input" value={authInput.username} onChange={onAuth('username')} />
            </Field>
            <Field label="密码" action={<button type="button" onClick={openReset} className="text-xs text-indigo-600 hover:text-indigo-500 font-medium">忘记密码？</button>}>
              <input type="password" autoComplete="current-password" className="input" value={authInput.password} onChange={onAuth('password')} />
            </Field>
            <button type="submit" disabled={loading} className="btn btn-primary w-full !mt-6">
              {loading && <RefreshCcw size={16} className="animate-spin" />} {loading ? '登录中…' : '登录'}
            </button>
          </form>
        ) : (
          <form onSubmit={handleRegister} className="space-y-4">
            <Field label="用户名" hint="3–32 位，可用字母、数字和 _ . -">
              <input type="text" autoComplete="username" className="input" value={authInput.username} onChange={onAuth('username')} />
            </Field>
            <Field label="密码">
              <input type="password" autoComplete="new-password" placeholder="至少 8 位" className="input" value={authInput.password} onChange={onAuth('password')} />
            </Field>
            <Field label="确认密码">
              <input type="password" autoComplete="new-password" className="input" value={authInput.confirmPassword} onChange={onAuth('confirmPassword')} />
            </Field>
            {serverInfo.registration === 'invite' && (
              <Field label="邀请码" hint="该服务器需要邀请码才能注册">
                <input type="text" className="input" value={inviteCode} onChange={e => { setInviteCode(e.target.value); setLoginError(''); }} />
              </Field>
            )}
            <button type="submit" disabled={loading} className="btn btn-primary w-full !mt-6">
              {loading && <RefreshCcw size={16} className="animate-spin" />} {loading ? '注册中…' : '创建账号'}
            </button>
          </form>
        )}
      </AuthShell>
    );
  }

  const fullMeowUrl = `${API_BASE}/${user.token}`;
  const displayName = username || user.username;
  const tabs = [
    { id: 'messages', label: '消息', icon: MessageSquare },
    { id: 'devices', label: '设备', icon: Smartphone, count: devices.length },
    { id: 'trash', label: '回收站', icon: Trash2 },
    { id: 'data', label: '备份', icon: Database },
    { id: 'security', label: '账号', icon: ShieldCheck },
    { id: 'settings', label: '设置', icon: Settings },
  ];
  const selectTab = (id) => {
    if (activeTab === id && (id === 'messages' || id === 'trash')) setMessagesRefreshKey(k => k + 1);
    setActiveTab(id);
  };

  return (
    <div className="min-h-screen pb-20">
      <nav className="sticky top-0 z-20 bg-white/75 backdrop-blur-xl border-b border-slate-200/70">
        <div className="max-w-4xl mx-auto px-4 h-14 flex items-center justify-between gap-4">
          <div className="flex items-center gap-2.5">
            <Logo />
            <span className="font-semibold text-slate-900">Meow Hub</span>
          </div>
          <div className="flex items-center gap-1">
            {displayName && (
              <div className="hidden sm:flex items-center gap-2 pl-1 pr-3 h-8 rounded-full bg-slate-100 text-sm text-slate-600 max-w-[14rem]">
                <span className="w-6 h-6 rounded-full bg-indigo-600 text-white text-xs font-semibold flex items-center justify-center flex-shrink-0">{displayName.slice(0, 1).toUpperCase()}</span>
                <span className="truncate" title={displayName}>{displayName}</span>
              </div>
            )}
            <button onClick={handleLogout} className="btn-ghost text-slate-500" title="退出登录"><LogOut size={16} /><span className="hidden sm:inline">退出</span></button>
          </div>
        </div>
      </nav>

      <main className="max-w-4xl mx-auto px-4 mt-6">
        {/* 推送地址 */}
        <section className="relative overflow-hidden rounded-2xl bg-gradient-to-br from-indigo-600 via-indigo-600 to-violet-600 text-white p-5 sm:p-6 shadow-lg shadow-indigo-600/20 mb-6">
          <div className="absolute -top-16 -right-10 w-48 h-48 rounded-full bg-white/10 blur-2xl pointer-events-none" />
          <div className="relative">
            <div className="flex items-center justify-between mb-3">
              <span className="text-sm font-medium text-indigo-100">我的推送地址</span>
              <span className="text-xs text-indigo-100/80">已添加 {devices.length} 台设备</span>
            </div>
            <div className="flex items-center gap-2 bg-white/10 border border-white/15 rounded-xl pl-3.5 pr-1.5 py-1.5 backdrop-blur-sm">
              <code className="flex-1 min-w-0 truncate text-sm font-mono">{fullMeowUrl}</code>
              <button onClick={() => copyToClipboard(fullMeowUrl, 'full-url')} className={`inline-flex items-center gap-1.5 h-8 px-3 rounded-lg text-sm font-medium transition flex-shrink-0 ${copyTip === 'full-url' ? 'bg-emerald-400/90 text-white' : 'bg-white text-indigo-700 hover:bg-indigo-50'}`}>
                {copyTip === 'full-url' ? <><Check size={14}/> 已复制</> : <><Copy size={14}/> 复制</>}
              </button>
            </div>
            <p className="text-xs text-indigo-100/90 mt-3 leading-relaxed">
              把这个地址填到 SMSForwarder 等支持 Bark 协议的应用里，消息就会推送到这里，并同时转发到你添加的设备。
            </p>
          </div>
        </section>

        {/* 选项卡 */}
        <div className="sticky top-14 z-10 -mx-4 px-4 py-2 mb-4 bg-slate-50/85 backdrop-blur-xl">
          <div className="flex gap-1 p-1 rounded-xl bg-slate-200/60 overflow-x-auto no-scrollbar">
            {tabs.map(({ id, label, icon: Icon, count }) => (
              <button key={id} onClick={() => selectTab(id)} className={`flex-1 min-w-fit inline-flex items-center justify-center gap-1.5 h-9 px-2.5 sm:px-3 rounded-lg text-sm font-medium whitespace-nowrap transition ${activeTab === id ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-500 hover:text-slate-800'}`}>
                <Icon size={16} className={`hidden sm:block ${activeTab === id ? 'text-indigo-600' : ''}`} />
                {label}
                {count > 0 && <span className={`text-[11px] px-1.5 rounded-full ${activeTab === id ? 'bg-indigo-50 text-indigo-600' : 'bg-slate-300/60 text-slate-500'}`}>{count}</span>}
              </button>
            ))}
          </div>
        </div>

        {activeTab === 'messages' && (
          <MessagesPanel apiBase={API_BASE} user={user} mode="inbox" refreshKey={messagesRefreshKey} onAuthFail={handleLogout} collapseLines={collapseLines} />
        )}

        {activeTab === 'trash' && (
          <MessagesPanel apiBase={API_BASE} user={user} mode="trash" refreshKey={messagesRefreshKey} onAuthFail={handleLogout} collapseLines={collapseLines} />
        )}

        {activeTab === 'devices' && (
          <div className="space-y-4 fade-up">
            <section className="card p-5">
              <h3 className="font-semibold text-slate-900">添加 Bark 设备</h3>
              <p className="text-sm text-slate-500 mt-1 mb-4">收到的每条推送都会同时转发到这里添加的所有设备。</p>
              <div className="flex flex-col sm:flex-row gap-2">
                <input type="text" placeholder="Bark 推送地址，如 https://api.day.app/你的Key" className="input flex-1" value={newDeviceUrl} onChange={e => { setNewDeviceUrl(e.target.value); setDeviceError(''); }} onKeyDown={e => e.key === 'Enter' && addDevice()} />
                <input type="text" maxLength={64} placeholder={`备注（可选，默认「${defaultDeviceNote(devices.map(d => d.note))}」）`} className="input sm:w-60" value={newDeviceNote} onChange={e => setNewDeviceNote(e.target.value)} onKeyDown={e => e.key === 'Enter' && addDevice()} />
                <button onClick={addDevice} disabled={!newDeviceUrl.trim()} className="btn btn-primary"><PlusCircle size={16}/> 添加</button>
              </div>
              {deviceError && <Notice type="error" text={deviceError} className="mt-3" />}
            </section>

            {devices.length === 0 ? (
              <EmptyState icon={Smartphone} title="还没有添加设备" text="添加 Bark 设备后，推送会同时转发到你的手机上。" />
            ) : (
              <section className="card divide-y divide-slate-100">
                {devices.map(d => (
                  <div key={d.id} className="group flex items-center gap-3 px-4 py-3.5">
                    <div className="w-10 h-10 rounded-xl bg-indigo-50 text-indigo-600 flex items-center justify-center flex-shrink-0">
                      <Smartphone size={18} />
                    </div>
                    <div className="min-w-0 flex-1">
                      {editingDevice?.id === d.id ? (
                        <div className="flex items-center gap-1.5">
                          <input
                            type="text"
                            autoFocus
                            maxLength={64}
                            placeholder="留空则使用默认名称"
                            className="input h-9"
                            value={editingDevice.note}
                            onChange={e => setEditingDevice({ ...editingDevice, note: e.target.value })}
                            onKeyDown={e => { if (e.key === 'Enter') saveDeviceNote(); if (e.key === 'Escape') setEditingDevice(null); }}
                          />
                          <button onClick={saveDeviceNote} className="icon-btn text-indigo-600 hover:text-indigo-700" title="保存"><Check size={16}/></button>
                          <button onClick={() => setEditingDevice(null)} className="icon-btn" title="取消"><X size={16}/></button>
                        </div>
                      ) : (
                        <div className="flex items-center gap-2">
                          <span className="font-medium text-slate-900 truncate">{d.note || `设备 ${d.id}`}</span>
                          <span className="text-[11px] text-slate-400 font-mono flex-shrink-0">#{d.id}</span>
                        </div>
                      )}
                      <p className="text-xs font-mono text-slate-400 truncate mt-0.5">{d.url}</p>
                    </div>
                    {editingDevice?.id !== d.id && (
                      <div className="flex items-center gap-0.5 sm:opacity-0 sm:group-hover:opacity-100 sm:focus-within:opacity-100 transition">
                        <button onClick={() => { setEditingDevice({ id: d.id, note: d.note || '' }); setDeviceError(''); }} className="icon-btn" title="修改备注"><Pencil size={15}/></button>
                        <button onClick={() => deleteDevice(d)} className="icon-btn hover:!text-rose-600 hover:!bg-rose-50" title="删除设备"><Trash2 size={15}/></button>
                      </div>
                    )}
                  </div>
                ))}
              </section>
            )}
          </div>
        )}

        {activeTab === 'data' && (
          <div className="space-y-4 fade-up">
            {dataMessage.text && <Notice type={dataMessage.type} text={dataMessage.text} />}
            <section className="card p-5 flex flex-col sm:flex-row sm:items-center gap-4">
              <div className="w-11 h-11 rounded-xl bg-indigo-50 text-indigo-600 flex items-center justify-center flex-shrink-0"><Download size={20} /></div>
              <div className="flex-1">
                <h3 className="font-semibold text-slate-900">导出数据</h3>
                <p className="text-sm text-slate-500 mt-1">导出一个 JSON 文件，包含你的设备和全部消息（不含回收站）。</p>
              </div>
              <button onClick={handleExport} disabled={loading} className="btn btn-secondary"><Download size={16}/> 下载备份</button>
            </section>
            <section className="card p-5">
              <div className="flex items-center gap-4 mb-4">
                <div className="w-11 h-11 rounded-xl bg-indigo-50 text-indigo-600 flex items-center justify-center flex-shrink-0"><Upload size={20} /></div>
                <div>
                  <h3 className="font-semibold text-slate-900">从备份导入</h3>
                  <p className="text-sm text-slate-500 mt-1">选择导入方式，再选择 Meow 导出的备份文件。</p>
                </div>
              </div>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                {[
                  { mode: 'append', title: '合并导入', text: '保留现有数据，追加备份里的内容', icon: PlusCircle, tone: 'indigo' },
                  { mode: 'overwrite', title: '覆盖导入', text: '清空现有设备和消息，换成备份里的内容', icon: RefreshCcw, tone: 'rose' },
                ].map(({ mode, title, text, icon: Icon, tone }) => (
                  <label key={mode} className={`relative cursor-pointer rounded-xl border p-4 transition hover:shadow-sm ${tone === 'rose' ? 'border-slate-200 hover:border-rose-300 hover:bg-rose-50/40' : 'border-slate-200 hover:border-indigo-300 hover:bg-indigo-50/40'} ${loading ? 'pointer-events-none opacity-60' : ''}`}>
                    <input type="file" accept=".json,application/json" className="sr-only" onChange={(e) => handleImport(e, mode)} />
                    <div className="flex items-center gap-2 font-medium text-slate-900">
                      <Icon size={16} className={tone === 'rose' ? 'text-rose-500' : 'text-indigo-500'} />
                      <span className={tone === 'rose' ? 'text-rose-600' : ''}>{title}</span>
                    </div>
                    <p className="text-xs text-slate-500 mt-1.5">{text}</p>
                  </label>
                ))}
              </div>
            </section>
          </div>
        )}

        {activeTab === 'settings' && (
          <div className="space-y-4 fade-up">
            <section className="card p-5">
              <div className="flex items-start gap-4">
                <div className="w-11 h-11 rounded-xl bg-indigo-50 text-indigo-600 flex items-center justify-center flex-shrink-0"><Rows3 size={20} /></div>
                <div className="flex-1 min-w-0">
                  <h3 className="font-semibold text-slate-900">折叠长消息</h3>
                  <p className="text-sm text-slate-500 mt-1">正文超过一定行数时只显示开头，点「展开全文」查看全部。验证码不受影响，始终显示。</p>
                </div>
                <Switch checked={settings.collapseLongMessages} onChange={v => updateSettings({ collapseLongMessages: v })} label="折叠长消息" />
              </div>
              <div className={`mt-5 pt-5 border-t border-slate-100 transition ${settings.collapseLongMessages ? '' : 'opacity-40 pointer-events-none'}`}>
                <p className="label">超过多少行时折叠</p>
                <div className="flex flex-wrap gap-2">
                  {['auto', ...COLLAPSE_LINE_OPTIONS].map(v => {
                    const active = String(settings.collapseLines) === String(v);
                    return (
                      <button key={v} type="button" onClick={() => updateSettings({ collapseLines: v })} className={`h-9 px-3.5 rounded-lg text-sm font-medium border transition ${active ? 'bg-indigo-600 border-indigo-600 text-white' : 'bg-white border-slate-200 text-slate-600 hover:border-slate-300'}`}>
                        {v === 'auto' ? '自动' : `${v} 行`}
                      </button>
                    );
                  })}
                </div>
                <p className="text-xs text-slate-400 mt-3">
                  自动：按屏幕可显示的高度调整，屏幕越高显示越多。当前屏幕为 {autoCollapseLines(viewportHeight)} 行。
                </p>
              </div>
            </section>
            <p className="text-xs text-slate-400 px-1">设置只保存在当前浏览器中。</p>
          </div>
        )}

        {activeTab === 'security' && (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4 fade-up">
            <section className="card p-5">
              <h3 className="font-semibold text-slate-900 flex items-center gap-2"><Key size={17} className="text-indigo-500"/> 修改用户名</h3>
              <p className="text-sm text-slate-500 mt-1 mb-4 break-all">当前用户名：<span className="font-mono text-slate-700">{displayName || '—'}</span></p>
              {nameMessage.text && <Notice type={nameMessage.type} text={nameMessage.text} className="mb-4" />}
              <form onSubmit={handleChangeUsername} className="space-y-3">
                <Field label="新用户名" hint="3–32 位，可用字母、数字和 _ . -">
                  <input type="text" autoComplete="username" className="input" value={nameInput.newUsername} onChange={clearOnChange(setNameInput, nameInput, 'newUsername', () => setNameMessage({ type: '', text: '' }))} />
                </Field>
                <Field label="当前密码">
                  <input type="password" autoComplete="current-password" className="input" value={nameInput.password} onChange={clearOnChange(setNameInput, nameInput, 'password', () => setNameMessage({ type: '', text: '' }))} />
                </Field>
                <button type="submit" disabled={loading} className="btn btn-dark w-full !mt-5">保存</button>
              </form>
              <p className="mt-3 text-xs text-slate-400">推送地址不会变，已经配置好的应用不用改。</p>
            </section>
            <section className="card p-5">
              <h3 className="font-semibold text-slate-900 flex items-center gap-2"><Lock size={17} className="text-indigo-500"/> 修改密码</h3>
              <p className="text-sm text-slate-500 mt-1 mb-4">忘记密码时，可以在登录页用推送到设备上的验证码找回。</p>
              {pwMessage.text && <Notice type={pwMessage.type} text={pwMessage.text} className="mb-4" />}
              <form onSubmit={handleChangePassword} className="space-y-3">
                <Field label="当前密码">
                  <input type="password" autoComplete="current-password" className="input" value={pwInput.current} onChange={clearOnChange(setPwInput, pwInput, 'current', () => setPwMessage({ type: '', text: '' }))} />
                </Field>
                <Field label="新密码">
                  <input type="password" autoComplete="new-password" placeholder="至少 8 位" className="input" value={pwInput.newPassword} onChange={clearOnChange(setPwInput, pwInput, 'newPassword', () => setPwMessage({ type: '', text: '' }))} />
                </Field>
                <Field label="确认新密码">
                  <input type="password" autoComplete="new-password" className="input" value={pwInput.confirmPassword} onChange={clearOnChange(setPwInput, pwInput, 'confirmPassword', () => setPwMessage({ type: '', text: '' }))} />
                </Field>
                <button type="submit" disabled={loading} className="btn btn-dark w-full !mt-5">保存</button>
              </form>
              {devices.length === 0 && (
                <Notice type="warn" text="你还没有添加设备，忘记密码时会收不到验证码。" className="mt-4" />
              )}
            </section>
          </div>
        )}
      </main>
    </div>
  );
}

function Logo({ size = 'sm', className = '' }) {
  const box = size === 'lg' ? 'w-14 h-14 rounded-2xl' : 'w-8 h-8 rounded-lg';
  return (
    <div className={`${box} bg-gradient-to-br from-indigo-500 to-violet-600 flex items-center justify-center shadow-md shadow-indigo-500/30 ${className}`}>
      <Send className="text-white" size={size === 'lg' ? 26 : 16} />
    </div>
  );
}

function ServerPicker({ apiBase, info, editing, input, onInput, onEdit, onCancel, onSave }) {
  if (editing) {
    return (
      <form className="mb-6" onSubmit={e => { e.preventDefault(); onSave(); }}>
        <Field label="服务器地址" hint="填写你部署的 Meow Hub 后端地址">
          <div className="flex gap-2">
            <input type="url" inputMode="url" placeholder="https://meow.example.com" className="input flex-1" value={input} onChange={e => onInput(e.target.value)} />
            <button type="submit" className="btn btn-primary shrink-0">连接</button>
          </div>
        </Field>
        {onCancel && <button type="button" onClick={onCancel} className="text-xs text-slate-400 hover:text-slate-600 mt-2">取消</button>}
      </form>
    );
  }
  const status = {
    checking: ['bg-slate-300', '正在连接…'],
    ok: ['bg-emerald-500', '已连接'],
    error: ['bg-red-500', '无法连接，或不是 Meow Hub 服务器'],
  }[info.status];
  return (
    <div className="mb-6 flex items-center gap-2 rounded-xl border border-slate-200 px-3 py-2 text-xs">
      <span className={`w-2 h-2 rounded-full shrink-0 ${status[0]}`} title={status[1]} />
      <span className="truncate text-slate-600 flex-1" title={status[1]}>{apiBase.replace(/^https?:\/\//, '')}</span>
      <button type="button" onClick={onEdit} className="text-indigo-600 hover:text-indigo-500 font-medium shrink-0">更换</button>
    </div>
  );
}

function AuthShell({ children }) {
  return (
    <div className="relative min-h-screen flex items-center justify-center p-4 overflow-hidden bg-slate-50">
      <div className="pointer-events-none absolute -top-40 -left-32 w-[28rem] h-[28rem] rounded-full bg-indigo-200/50 blur-3xl" />
      <div className="pointer-events-none absolute -bottom-40 -right-32 w-[28rem] h-[28rem] rounded-full bg-violet-200/40 blur-3xl" />
      <div className="relative w-full max-w-sm card p-7 fade-up">{children}</div>
    </div>
  );
}

function Field({ label, hint, action, children }) {
  return (
    <div>
      <div className="flex items-center justify-between">
        <span className="label">{label}</span>
        {action}
      </div>
      {children}
      {hint && <p className="text-xs text-slate-400 mt-1.5">{hint}</p>}
    </div>
  );
}

function CopyButton({ copied, onClick }) {
  return (
    <button type="button" onClick={onClick} className={`icon-btn flex-shrink-0 ${copied ? '!text-emerald-600' : 'text-indigo-600'}`} title={copied ? '已复制' : '复制'}>
      {copied ? <Check size={16} /> : <Copy size={16} />}
    </button>
  );
}

function Switch({ checked, onChange, label }) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      aria-label={label}
      onClick={() => onChange(!checked)}
      className={`relative inline-flex h-6 w-11 flex-shrink-0 items-center rounded-full transition ${checked ? 'bg-indigo-600' : 'bg-slate-300'}`}
    >
      <span className={`inline-block h-5 w-5 rounded-full bg-white shadow transition-transform ${checked ? 'translate-x-5.5' : 'translate-x-0.5'}`} />
    </button>
  );
}
