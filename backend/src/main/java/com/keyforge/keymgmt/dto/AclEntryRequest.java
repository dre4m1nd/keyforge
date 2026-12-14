package com.keyforge.keymgmt.dto;

import java.util.List;
import java.util.UUID;

public record AclEntryRequest(String principalType, UUID principalId, List<String> permissions) {
}
