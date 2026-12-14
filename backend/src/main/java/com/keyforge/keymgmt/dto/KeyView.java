package com.keyforge.keymgmt.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record KeyView(UUID id, String name, String type, String algorithm, String state, int activeVersion,
                      List<String> purposes, UUID ownerId, Instant createdAt, List<AclView> acl) {
}
