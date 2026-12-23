/**
 * crypto_key 表 MyBatis 访问接口，动态分页查询定义在 KeyMapper.xml。
 */
package com.keyforge.mapper;

import com.keyforge.pojo.entity.KeyDO;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface KeyMapper {

    @Select("SELECT * FROM crypto_key WHERE id = #{id}")
    KeyDO getById(UUID id);

    @Select("SELECT * FROM crypto_key WHERE id = #{id} FOR UPDATE")
    KeyDO getByIdForUpdate(UUID id);

    @Insert("""
            INSERT INTO crypto_key (id, name, type, algorithm, purposes, state, owner_id, active_version,
                                    quota_limit, quota_cap, quota_used, created_at, updated_at)
            VALUES (#{id}, #{name}, #{type}, #{algorithm}, #{purposes}, #{state}, #{ownerId},
                    #{activeVersion}, #{quotaLimit}, #{quotaCap}, #{quotaUsed}, #{createdAt}, #{updatedAt})
            """)
    int insertKey(KeyDO row);

    @Update("UPDATE crypto_key SET state = #{state}, updated_at = #{now} WHERE id = #{id}")
    int updateState(@Param("id") UUID id, @Param("state") String state, @Param("now") Instant now);

    @Update("UPDATE crypto_key SET active_version = #{version}, updated_at = #{now} WHERE id = #{id}")
    int updateActiveVersion(@Param("id") UUID id, @Param("version") int version,
                            @Param("now") Instant now);

    @Update("UPDATE crypto_key SET quota_limit = #{limit}, quota_cap = #{cap}, updated_at = #{now} WHERE id = #{id}")
    int updateKeyQuota(@Param("id") UUID id, @Param("limit") long limit, @Param("cap") long cap,
                    @Param("now") Instant now);

    @Update("""
            UPDATE crypto_key
            SET quota_used = quota_used + 1
            WHERE id = #{id} AND quota_used < quota_limit
            """)
    int consumeQuota(UUID id);

    List<KeyDO> listPage(@Param("state") String state, @Param("type") String type,
                         @Param("ownerId") UUID ownerId, @Param("limit") int limit,
                         @Param("offset") long offset);

    long countAllKeys(@Param("state") String state, @Param("type") String type,
                  @Param("ownerId") UUID ownerId);
}
