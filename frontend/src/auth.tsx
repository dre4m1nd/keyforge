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

export function useAuth(): AuthState {
  const value = useContext(AuthContext);
  if (!value) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return value;
}
