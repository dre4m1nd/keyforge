/**
 * kms_app_grant 表 MyBatis 访问接口。
 */
package com.keyforge.mapper;

import com.keyforge.pojo.entity.AppGrantDO;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface AppGrantMapper {

    @Select("""
            SELECT g.app_id, g.key_id, g.permissions, g.created_at,
                   k.name AS key_name, k.algorithm AS key_algorithm
            FROM kms_app_grant g
            JOIN crypto_key k ON k.id = g.key_id
            WHERE g.app_id = #{appId}
            ORDER BY g.created_at, g.key_id
            """)
    List<AppGrantDO> listByAppId(UUID appId);

    @Select("SELECT permissions FROM kms_app_grant WHERE app_id = #{appId} AND key_id = #{keyId}")
    String getPermissions(@Param("appId") UUID appId, @Param("keyId") UUID keyId);

    @Insert("""
            INSERT INTO kms_app_grant (app_id, key_id, permissions, created_at)
            VALUES (#{appId}, #{keyId}, #{permissions}, #{createdAt})
            ON CONFLICT (app_id, key_id) DO UPDATE SET permissions = EXCLUDED.permissions
            """)
    int saveGrant(@Param("appId") UUID appId, @Param("keyId") UUID keyId,
               @Param("permissions") String permissions, @Param("createdAt") java.time.Instant createdAt);

    @Delete("DELETE FROM kms_app_grant WHERE app_id = #{appId} AND key_id = #{keyId}")
    int deleteGrant(@Param("appId") UUID appId, @Param("keyId") UUID keyId);
}
