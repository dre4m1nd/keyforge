/**
 * API 层统一出口：按业务域拆分到同目录各模块（http/auth/keys/crypto/users/audit/apps/algorithms），
 * 这里聚合成单一 `api` 对象，页面继续以 `import { api } from '../api'` 使用。
 * 新增接口时放进对应业务域文件，不要重新堆回本文件。
 */

import { algorithmsApi } from './algorithms';
import { appsApi } from './apps';
import { auditApi } from './audit';
import { authApi } from './auth';
import { cryptoApi } from './crypto';
import { keysApi } from './keys';
import { usersApi } from './users';

export const api = {
  ...authApi,
  ...keysApi,
  ...cryptoApi,
  ...usersApi,
  ...auditApi,
  ...appsApi,
  ...algorithmsApi,
};

export { ApiError, errorCode, errorText, isForcedPasswordChange, toApiError } from './errors';
export type * from './types';
