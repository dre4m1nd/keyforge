package com.keyforge.usage;

import com.keyforge.common.ApiException;
import com.keyforge.common.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class QuotaService {

    private final KeyQuotaMapper quotaMapper;
    private final Clock clock;

    public QuotaService(KeyQuotaMapper quotaMapper, Clock clock) {
        this.quotaMapper = quotaMapper;
        this.clock = clock;
    }

    public void createQuota(UUID keyId, Long totalLimit, Long windowLimit, Integer windowSeconds) {
        KeyQuotaRow row = new KeyQuotaRow();
        row.setKeyId(keyId);
        row.setTotalLimit(totalLimit);
        row.setWindowLimit(windowLimit);
        row.setWindowSeconds(windowSeconds);
        row.setUsedTotal(0);
        row.setUsedWindow(0);
        row.setWindowStart(Instant.now(clock));
        row.setRowVersion(0);
        quotaMapper.insert(row);
    }

    public void consume(UUID keyId) {
        int updated = quotaMapper.consume(keyId, Instant.now(clock));
        if (updated == 0) {
            throw new ApiException(ErrorCode.QUOTA_EXCEEDED);
        }
    }

    public KeyQuotaRow view(UUID keyId) {
        KeyQuotaRow row = quotaMapper.find(keyId);
        if (row == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        return row;
    }
}
