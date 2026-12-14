import type { User } from '../api/types';

const TOKEN_KEY = 'kf.token';
const USER_KEY = 'kf.user';
const EVENT = 'kf:session';

export interface Session {
  token: string;
  user: User;
}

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

let current: Session | null = typeof window === 'undefined' ? null : read();

export function getSession(): Session | null {
  return current;
}

export function getToken(): string | null {
  return current?.token ?? null;
}

export function setSession(session: Session): void {
  current = session;
  sessionStorage.setItem(TOKEN_KEY, session.token);
  sessionStorage.setItem(USER_KEY, JSON.stringify(session.user));
  window.dispatchEvent(new Event(EVENT));
}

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
