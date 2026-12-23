/**
 * 审计级别枚举（L1–L4），并提供取较高等级的工具方法。
 */
package com.keyforge.pojo.enums;

public enum AuditLevelEnum {
    L1, L2, L3, L4;

    public static AuditLevelEnum max(AuditLevelEnum left, AuditLevelEnum right) {
        return left.ordinal() >= right.ordinal() ? left : right;
    }
}
