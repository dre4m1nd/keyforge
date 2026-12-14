package com.keyforge.audit;

public enum AuditLevel {
    L1, L2, L3, L4;

    public static AuditLevel max(AuditLevel left, AuditLevel right) {
        return left.ordinal() >= right.ordinal() ? left : right;
    }
}
