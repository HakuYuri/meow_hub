import { useEffect, useState } from 'react';

// 前端本地设置，保存在浏览器 localStorage，不上传服务器
const STORAGE_KEY = 'meow_settings';
const DEFAULTS = {
  collapseLongMessages: true,
  collapseLines: 'auto', // 'auto' 或固定行数
};

export const COLLAPSE_LINE_OPTIONS = [3, 5, 8, 12];

export function loadSettings() {
  try {
    return { ...DEFAULTS, ...JSON.parse(localStorage.getItem(STORAGE_KEY) || '{}') };
  } catch {
    return { ...DEFAULTS };
  }
}

export function saveSettings(settings) {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(settings));
}

// 自动模式：按可视区域高度（CSS 像素）决定折叠行数。
// 高 DPI 屏幕的 CSS 像素已按缩放换算，同样的字号在高 DPI 小屏上并不能多显示内容，
// 因此只看能显示多少内容的可视高度，不单独按 devicePixelRatio 放大阈值。
export function autoCollapseLines(viewportHeight) {
  if (viewportHeight < 700) return 4; // 小屏手机
  if (viewportHeight < 900) return 6; // 普通手机、小笔记本
  if (viewportHeight < 1200) return 8; // 常见桌面显示器
  return 10; // 大屏、竖屏显示器
}

export function useViewportHeight() {
  const [height, setHeight] = useState(() => window.innerHeight);
  useEffect(() => {
    const onResize = () => setHeight(window.innerHeight);
    window.addEventListener('resize', onResize);
    return () => window.removeEventListener('resize', onResize);
  }, []);
  return height;
}

// 返回当前生效的折叠行数；关闭折叠时返回 0
export function useCollapseLines(settings) {
  const viewportHeight = useViewportHeight();
  if (!settings.collapseLongMessages) return 0;
  return settings.collapseLines === 'auto' ? autoCollapseLines(viewportHeight) : Number(settings.collapseLines);
}
