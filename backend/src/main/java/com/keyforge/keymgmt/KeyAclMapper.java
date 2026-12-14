package com.keyforge.keymgmt;

import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface KeyAclMapper {

    @Insert("""
            INSERT INTO key_acl (key_id, principal_type, principal_id, permissions, created_at)
            VALUES (#{keyId}, #{principalType}, #{principalId}, #{permissions}, #{createdAt})
            ON CONFLICT (key_id, principal_type, principal_id)
            DO UPDATE SET permissions = EXCLUDED.permissions
            """)
    int upsert(KeyAclRow row);

    @Delete("""
            DELETE FROM key_acl
            WHERE key_id = #{keyId} AND principal_type = #{principalType} AND principal_id = #{principalId}
            """)
    int delete(@Param("keyId") UUID keyId, @Param("principalType") String principalType,
               @Param("principalId") UUID principalId);

    @Select("SELECT * FROM key_acl WHERE key_id = #{keyId} ORDER BY principal_type, principal_id")
    List<KeyAclRow> listByKey(UUID keyId);

    @Select("""
            SELECT * FROM key_acl
            WHERE key_id = #{keyId} AND principal_type = #{principalType} AND principal_id = #{principalId}
            """)
    KeyAclRow find(@Param("keyId") UUID keyId, @Param("principalType") String principalType,
                   @Param("principalId") UUID principalId);
}
