/**
 * 会话持久化：token 与用户信息存于 sessionStorage（刷新保留、关闭标签页失效）。
 * 模块内维护内存副本 current 供 axios 拦截器同步读取，
 * 所有写操作都会派发 kf:session 事件，AuthProvider 借此更新 React 状态。
 */

import type { User } from '../api/types';

const TOKEN_KEY = 'kf.token';
const USER_KEY = 'kf.user';
const EVENT = 'kf:session';

export interface Session {
  token: string;
  user: User;
}

// 从 sessionStorage 恢复会话；JSON 损坏或字段缺失时静默返回 null。
function read(): Session | null {
  try {
    const token = sessionStorage.getItem(TOKEN_KEY);
    const rawUser = sessionStorage.getItem(USER_KEY);
    if (!token || !rawUser) {
      return null;
    }
    return { token, user: JSON.parse(rawUser) as User };
  } catch {
    return null;
  }
}

// 内存镜像：导入时读取一次，SSR/测试环境无 window 时保持 null。
let current: Session | null = typeof window === 'undefined' ? null : read();

export function getSession(): Session | null {
  return current;
}

export function getToken(): string | null {
  return current?.token ?? null;
}

// 写入内存与 sessionStorage 并广播事件（登录成功、临时改密不需要调用）。
export function setSession(session: Session): void {
  current = session;
  sessionStorage.setItem(TOKEN_KEY, session.token);
  sessionStorage.setItem(USER_KEY, JSON.stringify(session.user));
  window.dispatchEvent(new Event(EVENT));
}

// 清理内存与存储并广播事件（主动退出、401 失效时调用）。
export function clearSession(): void {
  current = null;
  sessionStorage.removeItem(TOKEN_KEY);
  sessionStorage.removeItem(USER_KEY);
  window.dispatchEvent(new Event(EVENT));
}

export function onSessionChange(listener: () => void): () => void {
  window.addEventListener(EVENT, listener);
  return () => window.removeEventListener(EVENT, listener);
}
