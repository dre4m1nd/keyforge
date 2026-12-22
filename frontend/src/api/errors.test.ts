// 错误映射测试：KF 错误码中文文案、KF-1003 强制改密判定、axios 异常转 ApiError。
import { beforeEach, describe, expect, it } from 'vitest';
import { ApiError, errorText, isForcedPasswordChange, toApiError } from './errors';
import type { Problem, User } from './types';

const forcedUser: User = {
  id: '11111111-1111-1111-1111-111111111111',
  username: 'alice',
  role: 'USER',
  state: 'ACTIVE',
  mustChangePassword: true,
  quotaLimit: 1000,
  quotaUsed: 0,
  bannedAt: null,
  banReason: null,
  createdAt: '2026-12-10T00:00:00Z',
};

describe('api errors', () => {
  beforeEach(() => sessionStorage.clear());

  it('maps KF codes to Chinese UI text', () => {
    expect(
      errorText(
        new ApiError({
          type: 'about:blank',
          title: 'Bad Request',
          status: 400,
          code: 'KF-3002',
          detail: 'integrity',
          requestId: 'r1',
        }),
      ),
    ).toContain('完整性校验失败');
  });

  it('detects forced password change only when a token is present', () => {
    const forced: Problem = {
      type: 'about:blank',
      title: 'Forbidden',
      status: 403,
      code: 'KF-1003',
      detail: 'password change',
      requestId: 'r2',
      token: 'temp-token',
      user: forcedUser,
    };
    expect(isForcedPasswordChange(forced)).toBe(true);
    expect(isForcedPasswordChange({ ...forced, token: undefined })).toBe(false);
  });

  it('converts Axios-like problem payloads into ApiError', () => {
    const converted = toApiError({
      isAxiosError: true,
      response: {
        status: 409,
        data: {
          type: 'about:blank',
          title: 'Conflict',
          status: 409,
          code: 'KF-2003',
          detail: 'state',
          requestId: 'r3',
        },
      },
    });
    expect(converted).toBeInstanceOf(ApiError);
    expect(converted.code).toBe('KF-2003');
    expect(converted.status).toBe(409);
  });
});
