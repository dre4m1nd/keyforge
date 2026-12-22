/**
 * 登录态 Context：把 lib/session 的持久化会话暴露给组件树。
 * session 保存在 sessionStorage（刷新保留、关闭标签页失效），
 * 这里订阅 kf:session 事件以同步登录、登出以及 axios 拦截器在 401 时触发的清理。
 */

import type { ReactNode } from 'react';
import { createContext, useContext, useEffect, useMemo, useState } from 'react';
import { api } from './api';
import type { User } from './api/types';
import { clearSession, getSession, onSessionChange, type Session, setSession } from './lib/session';

interface AuthState {
  session: Session | null;
  user: User | null;
  signIn: (token: string, user: User) => void;
  signOut: () => Promise<void>;
}

const AuthContext = createContext<AuthState | null>(null);

// 初始化时读取一次本地会话；之后通过 onSessionChange 跟随 session.ts 的变更。
export function AuthProvider({ children }: { children: ReactNode }) {
  const [session, setSessionState] = useState<Session | null>(() => getSession());

  useEffect(() => onSessionChange(() => setSessionState(getSession())), []);

  const value = useMemo<AuthState>(
    () => ({
      session,
      user: session?.user ?? null,
      signIn: (token, user) => {
        setSession({ token, user });
        setSessionState({ token, user });
      },
      // 登出先尝试通知服务端吊销令牌；网络失败也必须在本地清空会话。
      signOut: async () => {
        try {
          await api.logout();
        } catch {
          // Session is cleared locally even if the server is unreachable.
        }
        clearSession();
        setSessionState(null);
      },
    }),
    [session],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

// 必须在 AuthProvider 内使用；否则说明组件树挂载顺序有误。
export function useAuth(): AuthState {
  const value = useContext(AuthContext);
  if (!value) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return value;
}
