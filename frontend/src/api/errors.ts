/**
 * 错误归一化层：把 axios 异常、后端 Problem JSON、本地抛出的 ApiError
 * 统一成 ApiError，并提供 KF 错误码 → 中文提示映射。
 */

import axios from 'axios';
import type { Problem } from './types';

// 保留 status/code/detail/requestId 以便页面做条件分支（如 401 清会话、KF-1003 强制改密）。
export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly detail: string;
  readonly requestId: string;
  readonly payload: Problem;

  constructor(problem: Problem) {
    super(problem.detail || problem.title);
    this.name = 'ApiError';
    this.status = problem.status;
    this.code = problem.code;
    this.detail = problem.detail;
    this.requestId = problem.requestId;
    this.payload = problem;
  }
}

/**
 * 任何 unknown 错误 → ApiError。
 * 网络不可达映射为 KF-NETWORK；503 映射为 KF-UNAVAILABLE；其余非标准响应映射为 KF-5001。
 */
export function toApiError(error: unknown): ApiError {
  if (error instanceof ApiError) {
    return error;
  }
  if (
    typeof error === 'object' &&
    error !== null &&
    'code' in error &&
    'status' in error &&
    'detail' in error
  ) {
    return new ApiError(error as Problem);
  }
  if (axios.isAxiosError(error)) {
    const status = error.response?.status ?? 0;
    const data = error.response?.data as Partial<Problem> | undefined;
    if (data?.code) {
      return new ApiError({
        type: data.type ?? 'about:blank',
        title: data.title ?? 'Request failed',
        status,
        code: data.code,
        detail: data.detail ?? 'request failed',
        requestId: data.requestId ?? '',
        token: data.token,
        user: data.user,
      });
    }
    return new ApiError({
      type: 'about:blank',
      title: 'Network error',
      status,
      code: status === 0 ? 'KF-NETWORK' : status === 503 ? 'KF-UNAVAILABLE' : 'KF-5001',
      detail:
        status === 0
          ? '无法连接服务端，请确认后端已启动'
          : status === 503
            ? '服务暂时不可用，请稍后重试'
            : '服务端返回了非标准错误响应',
      requestId: '',
    });
  }
  return new ApiError({
    type: 'about:blank',
    title: 'Unexpected error',
    status: 0,
    code: 'KF-UNKNOWN',
    detail: error instanceof Error ? error.message : '未知错误',
    requestId: '',
  });
}

// 业务错误码到用户可读文案的兜底映射；未收录的错误码回退为后端 detail。
const MESSAGES: Record<string, string> = {
  'KF-1001': '用户名或口令不正确',
  'KF-1002': '会话无效或已过期，请重新登录',
  'KF-1003': '首次登录或口令被重置，必须先修改口令',
  'KF-1004': '账户已锁定、禁用或封禁',
  'KF-1005': '用户名已存在',
  'KF-2001': '当前角色不允许此操作',
  'KF-2002': '资源不存在或不可见',
  'KF-2003': '密钥或版本状态不允许此操作',
  'KF-2007': '密钥或账户配额已耗尽',
  'KF-2008': '请求过于频繁，请稍后重试',
  'KF-2009': '算法已被管理员停用',
  'KF-2010': '密钥已被冻结（所属账户被封禁）',
  'KF-3001': '请求格式非法或输入不是合法 Base64',
  'KF-3002': '完整性校验失败（AAD 或密文被修改）',
  'KF-3003': '不支持的信封版本、算法或用途',
  'KF-3004': 'payload 超过 1 MiB 限制',
  'KF-4001': '审计服务不可用，敏感操作已拒绝',
  'KF-4002': '认证或限流依赖不可用',
  'KF-5001': '服务端内部错误',
  'KF-UNAVAILABLE': '服务暂时不可用，请稍后重试',
  'KF-NETWORK': '无法连接服务端',
};

// 页面展示错误时的统一入口。
export function errorText(error: unknown): string {
  const apiError = toApiError(error);
  return MESSAGES[apiError.code] ?? apiError.detail;
}

export function errorCode(error: unknown): string {
  return toApiError(error).code;
}

// 登录返回 403 + KF-1003 且携带非空临时 token，表示必须先完成改密。
export function isForcedPasswordChange(
  error: unknown,
): error is ApiError & { payload: Problem & { token: string } } {
  const apiError = toApiError(error);
  return (
    apiError.status === 403 &&
    apiError.code === 'KF-1003' &&
    typeof apiError.payload.token === 'string' &&
    apiError.payload.token.length > 0
  );
}
