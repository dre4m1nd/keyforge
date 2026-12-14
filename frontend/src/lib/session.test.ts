import { beforeEach, describe, expect, it } from 'vitest';
import type { User } from '../api/types';
import { clearSession, getSession, getToken, setSession } from './session';

const user: User = {
  id: '11111111-1111-1111-1111-111111111111',
  username: 'admin',
  role: 'ADMIN',
  state: 'ACTIVE',
  mustChangePassword: false,
  createdAt: '2026-12-10T00:00:00Z',
};

describe('session store', () => {
  beforeEach(() => {
    sessionStorage.clear();
    clearSession();
  });

  it('keeps the token in memory and sessionStorage only', () => {
    setSession({ token: 'opaque-token', user });
    expect(getToken()).toBe('opaque-token');
    expect(getSession()?.user.username).toBe('admin');
    expect(sessionStorage.getItem('kf.token')).toBe('opaque-token');
    expect(localStorage.getItem('kf.token')).toBeNull();
  });

  it('clears both memory and storage on logout', () => {
    setSession({ token: 'opaque-token', user });
    clearSession();
    expect(getSession()).toBeNull();
    expect(sessionStorage.getItem('kf.user')).toBeNull();
  });
});
