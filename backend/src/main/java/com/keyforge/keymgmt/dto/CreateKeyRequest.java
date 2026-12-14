package com.keyforge.keymgmt.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record CreateKeyRequest(@NotBlank String name, @NotBlank String type, @NotBlank String algorithm,
                               @NotEmpty List<String> purposes, QuotaRequest quota,
                               List<AclEntryRequest> acl) {
}
