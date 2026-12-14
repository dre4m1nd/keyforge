package com.keyforge.auditoutbox;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface AuditOutboxMapper {

    @Insert("""
            INSERT INTO audit_outbox (id, event_json, state, attempts, next_attempt_at, created_at)
            VALUES (#{id}, #{eventJson}, #{state}, #{attempts}, #{nextAttemptAt}, #{createdAt})
            """)
    int insert(AuditOutboxRow row);

    @Select("""
            SELECT * FROM audit_outbox
            WHERE state = 'PENDING' AND next_attempt_at <= now()
            ORDER BY next_attempt_at
            LIMIT 10
            """)
    List<AuditOutboxRow> pending();

    @Update("UPDATE audit_outbox SET state = 'DONE' WHERE id = #{id}")
    int markDone(UUID id);

    @Update("""
            UPDATE audit_outbox
            SET attempts = attempts + 1,
                next_attempt_at = #{nextAttemptAt},
                state = CASE WHEN attempts + 1 >= #{maxAttempts} THEN 'DEAD' ELSE 'PENDING' END
            WHERE id = #{id}
            """)
    int retryLater(@Param("id") UUID id, @Param("nextAttemptAt") Instant nextAttemptAt,
                   @Param("maxAttempts") int maxAttempts);
}
