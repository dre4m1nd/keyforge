/**
 * kms_app_credential 表 MyBatis 访问接口。
 */
package com.keyforge.mapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import com.keyforge.pojo.entity.AppCredentialDO;

public interface AppCredentialMapper {

    @Insert("""
            INSERT INTO kms_app_credential (id, app_id, access_key_id, secret_hash, secret_hint, state,
                                            note, last_used_at, created_at, revoked_at)
            VALUES (#{id}, #{appId}, #{accessKeyId}, #{secretHash}, #{secretHint}, #{state},
                    #{note}, #{lastUsedAt}, #{createdAt}, #{revokedAt})
            """)
    int insertCredential(AppCredentialDO row);

    @Select("SELECT * FROM kms_app_credential WHERE id = #{id}")
    AppCredentialDO getById(UUID id);

    @Select("SELECT * FROM kms_app_credential WHERE access_key_id = #{accessKeyId}")
    AppCredentialDO getByAccessKeyId(String accessKeyId);

    @Select("SELECT * FROM kms_app_credential WHERE app_id = #{appId} ORDER BY created_at DESC, id")
    List<AppCredentialDO> listByAppId(UUID appId);

    @Update("""
            UPDATE kms_app_credential
            SET state = 'REVOKED', revoked_at = #{now}
            WHERE id = #{id} AND state = 'ACTIVE'
            """)
    int revokeCredential(@Param("id") UUID id, @Param("now") Instant now);

    @Update("""
            UPDATE kms_app_credential
            SET note = #{note}
            WHERE id = #{id} AND state = 'ACTIVE'
            """)
    int updateNote(@Param("id") UUID id, @Param("note") String note);

    @Update("""
            UPDATE kms_app_credential
            SET state = 'REVOKED', revoked_at = #{now}
            WHERE app_id = #{appId} AND state = 'ACTIVE'
            """)
    int revokeAllByAppId(@Param("appId") UUID appId, @Param("now") Instant now);

    @Update("""
            UPDATE kms_app_credential
            SET last_used_at = #{now}
            WHERE id = #{id} AND (last_used_at IS NULL OR last_used_at < #{threshold})
            """)
    int updateLastUsed(@Param("id") UUID id, @Param("now") Instant now, @Param("threshold") Instant threshold);
}
