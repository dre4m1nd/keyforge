package com.keyforge.keymgmt.dto;

import java.util.List;
import java.util.UUID;

public record AclView(String principalType, UUID principalId, List<String> permissions) {
}
