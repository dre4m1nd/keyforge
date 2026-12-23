/**
 * audit_event 表 MyBatis 访问接口。
 */
package com.keyforge.mapper;

import com.keyforge.pojo.entity.AuditEventDO;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface AuditEventMapper {

    @Select("SELECT * FROM audit_event WHERE seq = #{seq}")
    AuditEventDO getBySeq(long seq);

    @Select("""
            <script>
            SELECT * FROM audit_event
            <where>
                <if test="viewerId != null">AND (actor_id = #{viewerId} OR owner_id = #{viewerId})</if>
                <if test="severity != null">AND severity = #{severity}</if>
                <if test="action != null">AND action = #{action}</if>
                <if test="actorId != null">AND actor_id = #{actorId}</if>
                <if test="resourceId != null">AND resource_id = #{resourceId}</if>
                <if test="outcome != null">AND outcome = #{outcome}</if>
                <if test="from != null">AND ts &gt;= #{from}</if>
                <if test="to != null">AND ts &lt;= #{to}</if>
            </where>
            ORDER BY seq DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<AuditEventDO> listAuditEvents(@Param("viewerId") UUID viewerId, @Param("severity") String severity,
                              @Param("action") String action, @Param("actorId") UUID actorId,
                              @Param("resourceId") String resourceId, @Param("outcome") String outcome,
                              @Param("from") Instant from, @Param("to") Instant to,
                              @Param("limit") int limit, @Param("offset") long offset);

    @Select("""
            <script>
            SELECT count(*) FROM audit_event
            <where>
                <if test="viewerId != null">AND (actor_id = #{viewerId} OR owner_id = #{viewerId})</if>
                <if test="severity != null">AND severity = #{severity}</if>
                <if test="action != null">AND action = #{action}</if>
                <if test="actorId != null">AND actor_id = #{actorId}</if>
                <if test="resourceId != null">AND resource_id = #{resourceId}</if>
                <if test="outcome != null">AND outcome = #{outcome}</if>
                <if test="from != null">AND ts &gt;= #{from}</if>
                <if test="to != null">AND ts &lt;= #{to}</if>
            </where>
            </script>
            """)
    long countAuditEvents(@Param("viewerId") UUID viewerId, @Param("severity") String severity,
                    @Param("action") String action, @Param("actorId") UUID actorId,
                    @Param("resourceId") String resourceId, @Param("outcome") String outcome,
                    @Param("from") Instant from, @Param("to") Instant to);

    @Insert("""
            INSERT INTO audit_event (ts, severity, action, actor_id, actor_role, owner_id,
                                     resource_type, resource_id, outcome, error_code, admin_override,
                                     client_ip, request_id, detail_json)
            VALUES (#{ts}, #{severity}, #{action}, #{actorId,jdbcType=OTHER}, #{actorRole},
                    #{ownerId,jdbcType=OTHER}, #{resourceType}, #{resourceId}, #{outcome},
                    #{errorCode}, #{adminOverride}, #{clientIp}, #{requestId}, #{detailJson})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "seq", keyColumn = "seq")
    int insertAuditEvent(AuditEventDO row);
}
