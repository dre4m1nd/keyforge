package com.keyforge.auth;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface UserMapper {

    @Select("SELECT * FROM app_user WHERE username = #{username}")
    UserRow findByUsername(String username);

    @Select("SELECT * FROM app_user WHERE id = #{id}")
    UserRow findById(UUID id);

    @Select("SELECT count(*) FROM app_user")
    long count();

    @Select("SELECT count(*) FROM app_user WHERE role = #{role}")
    long countByRole(String role);

    @Select("""
            SELECT * FROM app_user
            ORDER BY created_at DESC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<UserRow> page(@Param("limit") int limit, @Param("offset") long offset);

    @Insert("""
            INSERT INTO app_user (id, username, password_hash, role, state, must_change_password,
                                  failed_attempts, locked_until, created_at, updated_at)
            VALUES (#{id}, #{username}, #{passwordHash}, #{role}, #{state}, #{mustChangePassword},
                    #{failedAttempts}, #{lockedUntil}, #{createdAt}, #{updatedAt})
            """)
    int insert(UserRow row);

    @Update("""
            UPDATE app_user
            SET failed_attempts = failed_attempts + 1,
                locked_until = CASE WHEN failed_attempts + 1 >= #{threshold} THEN #{lockUntil} ELSE locked_until END,
                updated_at = #{now}
            WHERE id = #{id}
            """)
    int incrementFailure(@Param("id") UUID id, @Param("threshold") int threshold,
                         @Param("lockUntil") Instant lockUntil, @Param("now") Instant now);

    @Update("""
            UPDATE app_user
            SET failed_attempts = 0, locked_until = NULL, updated_at = #{now}
            WHERE id = #{id}
            """)
    int resetFailures(@Param("id") UUID id, @Param("now") Instant now);

    @Update("""
            UPDATE app_user
            SET password_hash = #{passwordHash}, must_change_password = false, updated_at = #{now}
            WHERE id = #{id}
            """)
    int updatePassword(@Param("id") UUID id, @Param("passwordHash") String passwordHash,
                       @Param("now") Instant now);

    @Update("""
            UPDATE app_user
            SET password_hash = #{passwordHash}, must_change_password = true,
                failed_attempts = 0, locked_until = NULL, updated_at = #{now}
            WHERE id = #{id}
            """)
    int resetPassword(@Param("id") UUID id, @Param("passwordHash") String passwordHash,
                      @Param("now") Instant now);

    @Update("""
            UPDATE app_user
            SET role = COALESCE(#{role}, role),
                state = COALESCE(#{state}, state),
                updated_at = #{now}
            WHERE id = #{id}
            """)
    int updateRoleState(@Param("id") UUID id, @Param("role") String role,
                        @Param("state") String state, @Param("now") Instant now);
}
