package com.keyforge.policy;

import com.keyforge.common.Actor;
import com.keyforge.common.ApiException;
import com.keyforge.common.ErrorCode;
import com.keyforge.keymgmt.KeyAclRow;
import com.keyforge.keymgmt.KeyAclMapper;
import com.keyforge.keymgmt.KeyRow;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class AccessPolicyService {

    private final KeyAclMapper aclMapper;

    public AccessPolicyService(KeyAclMapper aclMapper) {
        this.aclMapper = aclMapper;
    }

    public boolean canSee(Actor actor, KeyRow key) {
        if (isAdminOrAuditor(actor)) {
            return true;
        }
        KeyAclRow acl = aclMapper.find(key.getId(), "USER", actor.id());
        return acl != null;
    }

    public void requirePermission(Actor actor, KeyRow key, String permission) {
        if (!"USER".equals(actor.role())) {
            throw new ApiException(ErrorCode.FORBIDDEN_ROLE);
        }
        KeyAclRow acl = aclMapper.find(key.getId(), "USER", actor.id());
        if (acl == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        Set<String> permissions = split(acl.getPermissions());
        if (!permissions.contains(permission)) {
            throw new ApiException(ErrorCode.FORBIDDEN_ROLE);
        }
        if (!split(key.getPurposes()).contains(permission)) {
            throw new ApiException(ErrorCode.FORBIDDEN_ROLE);
        }
    }

    public boolean isAdmin(Actor actor) {
        return "ADMIN".equals(actor.role());
    }

    public boolean isAdminOrAuditor(Actor actor) {
        return "ADMIN".equals(actor.role()) || "AUDITOR".equals(actor.role());
    }

    private static Set<String> split(String value) {
        if (value == null || value.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(value.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                .collect(Collectors.toSet());
    }
}
