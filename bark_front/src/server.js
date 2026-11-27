// 后端地址的解析顺序：用户在登录页填写的地址 > 部署时的 config.json > 构建时的 VITE_API_BASE。
// 源码里不写死任何服务器地址，自建者在 static/config.json 中配置自己的后端（该文件不纳入版本库）。
const STORAGE_KEY = 'meow_api_base';

let deployedBase = '';

export const normalizeBase = (value) => (value || '').trim().replace(/\/+$/, '');

export async function loadDeployConfig() {
  try {
    const res = await fetch(`${import.meta.env.BASE_URL}config.json`, { cache: 'no-store' });
    if (res.ok) deployedBase = normalizeBase((await res.json()).apiBase);
  } catch {
    // 没有 config.json 时由用户在登录页填写
  }
}

export const getDefaultBase = () => deployedBase || normalizeBase(import.meta.env.VITE_API_BASE);
export const getSavedBase = () => normalizeBase(localStorage.getItem(STORAGE_KEY)) || getDefaultBase();

export function saveBase(value) {
  const base = normalizeBase(value);
  if (base && base !== getDefaultBase()) localStorage.setItem(STORAGE_KEY, base);
  else localStorage.removeItem(STORAGE_KEY);
  return base || getDefaultBase();
}

// 确认地址确实是 Meow Hub，并取得注册模式（open / invite / closed）
export async function fetchServerInfo(base) {
  const res = await fetch(`${base}/server/info`, { cache: 'no-store' });
  if (!res.ok) throw new Error('not meow');
  const info = await res.json();
  if (info.name !== 'meow-hub') throw new Error('not meow');
  return info;
}
