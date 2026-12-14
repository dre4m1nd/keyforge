package com.keyforge.algorithm;

import com.keyforge.algorithm.dto.AlgorithmView;
import com.keyforge.audit.AuditLevel;
import com.keyforge.audit.AuditService;
import com.keyforge.auth.ActorProvider;
import com.keyforge.common.Actor;
import com.keyforge.common.ApiException;
import com.keyforge.common.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AlgorithmPolicyService {

    private static final Set<String> SUPPORTED = Set.of("SM4-GCM", "SM2");

    private final AlgorithmPolicyMapper mapper;
    private final ActorProvider actorProvider;
    private final AuditService auditService;
    private final Clock clock;

    public AlgorithmPolicyService(AlgorithmPolicyMapper mapper, ActorProvider actorProvider,
                                  AuditService auditService, Clock clock) {
        this.mapper = mapper;
        this.actorProvider = actorProvider;
        this.auditService = auditService;
        this.clock = clock;
    }

    public List<AlgorithmView> list() {
        return mapper.findAll().stream()
                .map(row -> new AlgorithmView(row.getAlgorithm(), row.isEnabled(), row.getReason(),
                        row.getUpdatedAt()))
                .toList();
    }

    public boolean isEnabled(String algorithm) {
        AlgorithmPolicyRow row = mapper.find(algorithm);
        return row != null && row.isEnabled();
    }

    @Transactional
    public AlgorithmView update(String algorithm, boolean enabled, String reason) {
        if (!SUPPORTED.contains(algorithm)) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "unsupported algorithm");
        }
        if (reason == null || reason.trim().length() < 4 || reason.length() > 200) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "reason must be 4-200 characters");
        }
        Actor actor = actorProvider.current();
        AlgorithmPolicyRow existing = mapper.find(algorithm);
        if (existing == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        Instant now = Instant.now(clock);
        existing.setEnabled(enabled);
        existing.setReason(reason.trim());
        existing.setUpdatedBy(actor.id());
        existing.setUpdatedAt(now);
        mapper.update(existing);
        auditService.record(actor, AuditLevel.L3, "ALGORITHM_POLICY", "ALGORITHM", algorithm, null, false,
                "SUCCESS", null, Map.of("enabled", enabled, "reason", reason.trim()));
        return new AlgorithmView(algorithm, enabled, reason.trim(), now);
    }
}
