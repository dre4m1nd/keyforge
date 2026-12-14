package com.keyforge.keymgmt.dto;

import com.keyforge.keymgmt.KeyRow;

public record KeyResponse(KeyView key) {

    public static KeyResponse of(KeyRow row, boolean frozen, String frozenReason) {
        return new KeyResponse(new KeyView(row.getId(), row.getName(), row.getType(), row.getAlgorithm(),
                row.getState(), row.getActiveVersion(), purposes(row.getPurposes()), row.getOwnerId(),
                row.getQuotaLimit(), row.getQuotaCap(), row.getQuotaUsed(), frozen, frozenReason,
                row.getCreatedAt()));
    }

    public static java.util.List<String> purposes(String purposes) {
        if (purposes == null || purposes.isBlank()) {
            return java.util.List.of();
        }
        return java.util.Arrays.stream(purposes.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }
}
