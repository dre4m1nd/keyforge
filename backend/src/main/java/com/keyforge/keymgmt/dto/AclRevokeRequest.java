package com.keyforge.keymgmt.dto;

import java.util.UUID;

public record AclRevokeRequest(String principalType, UUID principalId) {
}
