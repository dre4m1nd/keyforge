/**
 * app_user 表 MyBatis 访问接口。
 */
package com.keyforge.mapper;

import com.keyforge.pojo.entity.UserDO;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface UserMapper {

    @Select("SELECT * FROM app_user WHERE username = #{username}")
    UserDO getByUsername(String username);

    @Select("SELECT * FROM app_user WHERE id = #{id}")
    UserDO getById(UUID id);

    @Select("SELECT count(*) FROM app_user WHERE role = #{role}")
    long countByRole(String role);

    @Insert("""
            INSERT INTO app_user (id, username, password_hash, role, state, must_change_password,
                                  failed_attempts, locked_until, quota_limit, quota_used,
                                  created_at, updated_at)
            VALUES (#{id}, #{username}, #{passwordHash}, #{role}, #{state}, #{mustChangePassword},
                    #{failedAttempts}, #{lockedUntil}, #{quotaLimit}, #{quotaUsed},
                    #{createdAt}, #{updatedAt})
            """)
    int insertUser(UserDO row);

    @Update("""
            UPDATE app_user
            SET failed_attempts = failed_attempts + 1,
                locked_until = CASE WHEN failed_attempts + 1 >= #{threshold} THEN #{lockUntil} ELSE locked_until END,
                updated_at = #{now}
            WHERE id = #{id}
            """)
    int incrementFailedAttempts(@Param("id") UUID id, @Param("threshold") int threshold,
                         @Param("lockUntil") Instant lockUntil, @Param("now") Instant now);

    @Update("""
            UPDATE app_user
            SET failed_attempts = 0, locked_until = NULL, updated_at = #{now}
            WHERE id = #{id}
            """)
    int resetFailedAttempts(@Param("id") UUID id, @Param("now") Instant now);

    @Update("""
            UPDATE app_user
            SET password_hash = #{passwordHash}, must_change_password = false, updated_at = #{now}
            WHERE id = #{id}
            """)
    int updatePassword(@Param("id") UUID id, @Param("passwordHash") String passwordHash,
                       @Param("now") Instant now);

    @Select("""
            <script>
            SELECT * FROM app_user
            <where>
                <if test="role != null">AND role = #{role}</if>
                <if test="state != null">AND state = #{state}</if>
            </where>
            ORDER BY created_at DESC, id
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<UserDO> listPage(@Param("role") String role, @Param("state") String state,
                       @Param("limit") int limit, @Param("offset") long offset);

    @Select("""
            <script>
            SELECT count(*) FROM app_user
            <where>
                <if test="role != null">AND role = #{role}</if>
                <if test="state != null">AND state = #{state}</if>
            </where>
            </script>
            """)
    long countUsers(@Param("role") String role, @Param("state") String state);

    @Update("""
            UPDATE app_user
            SET state = #{state}, banned_at = #{bannedAt}, ban_reason = #{banReason}, updated_at = #{now}
            WHERE id = #{id}
            """)
    int updateBanState(@Param("id") UUID id, @Param("state") String state,
                       @Param("bannedAt") Instant bannedAt, @Param("banReason") String banReason,
                       @Param("now") Instant now);

    @Update("UPDATE app_user SET quota_limit = #{limit}, updated_at = #{now} WHERE id = #{id}")
    int updateQuotaLimit(@Param("id") UUID id, @Param("limit") long limit, @Param("now") Instant now);

    @Update("""
            UPDATE app_user
            SET quota_used = quota_used + 1
            WHERE id = #{id} AND quota_used < quota_limit
            """)
    int consumeQuota(UUID id);
}
