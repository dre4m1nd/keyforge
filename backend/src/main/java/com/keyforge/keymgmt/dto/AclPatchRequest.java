package com.keyforge.keymgmt.dto;

import java.util.List;

public record AclPatchRequest(List<AclEntryRequest> grants, List<AclRevokeRequest> revokes) {
}
