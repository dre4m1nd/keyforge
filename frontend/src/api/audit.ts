/**
 * 审计日志查询接口。
 * 可见范围由后端裁剪：USER 仅与自己相关（actorId 或 ownerId），ADMIN/AUDITOR 可见全部。
 */

import { http } from './http';
import type { AuditEvent, PageResponse } from './types';

export const auditApi = {
  async auditEvents(params: {
    severity?: string;
    action?: string;
    actorId?: string;
    resourceId?: string;
    outcome?: string;
    from?: string;
    to?: string;
    page?: number;
    size?: number;
  }): Promise<PageResponse<AuditEvent>> {
    const { data } = await http.get<PageResponse<AuditEvent>>('/audit/events', { params });
    return data;
  },

  async auditEvent(seq: number): Promise<AuditEvent> {
    const { data } = await http.get<AuditEvent>(`/audit/events/${seq}`);
    return data;
  },
};
