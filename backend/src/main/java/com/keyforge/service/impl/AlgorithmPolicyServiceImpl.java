/**
 * 算法策略服务实现。
 */
package com.keyforge.service.impl;

import com.keyforge.annotation.AuditLog;
import com.keyforge.service.AlgorithmPolicyService;
import com.keyforge.pojo.entity.AlgorithmPolicyRow;
import com.keyforge.mapper.AlgorithmPolicyMapper;
import com.keyforge.pojo.vo.AlgorithmVO;
import com.keyforge.pojo.enums.AuditLevel;
import com.keyforge.security.ActorProvider;
import com.keyforge.common.Actor;
import com.keyforge.common.ApiException;
import com.keyforge.common.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AlgorithmPolicyServiceImpl implements AlgorithmPolicyService {

    private static final Set<String> SUPPORTED = Set.of("SM4-GCM", "SM2");

    private final AlgorithmPolicyMapper mapper;
    private final ActorProvider actorProvider;
    private final Clock clock;

    public AlgorithmPolicyServiceImpl(AlgorithmPolicyMapper mapper, ActorProvider actorProvider, Clock clock) {
        this.mapper = mapper;
        this.actorProvider = actorProvider;
        this.clock = clock;
    }

    public List<AlgorithmVO> list() {
        return mapper.findAll().stream()
                .map(row -> new AlgorithmVO(row.getAlgorithm(), row.isEnabled(), row.getReason(),
                        row.getUpdatedAt()))
                .toList();
    }

    public boolean isEnabled(String algorithm) {
        AlgorithmPolicyRow row = mapper.find(algorithm);
        return row != null && row.isEnabled();
    }

    @AuditLog(action = "ALGORITHM_POLICY", level = AuditLevel.L3, resourceType = "ALGORITHM",
            resourceId = "#p0",
            detail = "{'enabled': #p1, 'reason': #p2.trim()}")
    @Transactional
    public AlgorithmVO update(String algorithm, boolean enabled, String reason) {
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
        return new AlgorithmVO(algorithm, enabled, reason.trim(), now);
    }
}
