package com.keyforge.audit;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface AuditEventMapper {

    @Select("SELECT * FROM audit_event ORDER BY seq DESC LIMIT 1")
    AuditEventRow lastEvent();

    @Select("SELECT * FROM audit_event WHERE seq = #{seq}")
    AuditEventRow findBySeq(long seq);

    @Select("SELECT * FROM audit_event WHERE seq BETWEEN #{fromSeq} AND #{toSeq} ORDER BY seq ASC")
    List<AuditEventRow> findRange(@Param("fromSeq") long fromSeq, @Param("toSeq") long toSeq);

    @Select("SELECT COALESCE(MAX(seq), 0) FROM audit_event")
    long maxSeq();

    List<AuditEventRow> query(@Param("action") String action, @Param("actorId") UUID actorId,
                              @Param("resourceId") String resourceId, @Param("outcome") String outcome,
                              @Param("phase") String phase, @Param("fromSeq") Long fromSeq,
                              @Param("toSeq") Long toSeq, @Param("limit") int limit, @Param("offset") long offset);

    long countQuery(@Param("action") String action, @Param("actorId") UUID actorId,
                    @Param("resourceId") String resourceId, @Param("outcome") String outcome,
                    @Param("phase") String phase, @Param("fromSeq") Long fromSeq,
                    @Param("toSeq") Long toSeq);

    @Insert("""
            INSERT INTO audit_event (seq, ts, phase, action, actor_id, actor_role, resource_type,
                                     resource_id, outcome, error_code, client_ip, request_id,
                                     detail_json, prev_hash, entry_hash, mac, event_id)
            VALUES (#{seq}, #{ts}, #{phase}, #{action}, #{actorId,jdbcType=OTHER}, #{actorRole},
                    #{resourceType}, #{resourceId}, #{outcome}, #{errorCode}, #{clientIp}, #{requestId},
                    #{detailJson}, #{prevHash}, #{entryHash}, #{mac}, #{eventId,jdbcType=OTHER})
            ON CONFLICT (event_id) DO NOTHING
            """)
    int insert(AuditEventRow row);

    @Select("SELECT * FROM audit_checkpoint WHERE id = 1")
    AuditCheckpointRow checkpoint();

    @Update("""
            UPDATE audit_checkpoint
            SET last_verified_seq = #{seq}, last_verified_hash = #{hash}, updated_at = #{now}
            WHERE id = 1
            """)
    int updateCheckpoint(@Param("seq") long seq, @Param("hash") byte[] hash,
                         @Param("now") Instant now);
}
