/**
 * kms_app 表 MyBatis 访问接口。
 */
package com.keyforge.mapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import com.keyforge.pojo.entity.AppDO;

public interface AppMapper {

    @Select("SELECT * FROM kms_app WHERE id = #{id}")
    AppDO getById(UUID id);

    @Select("SELECT * FROM kms_app WHERE id = #{id} FOR UPDATE")
    AppDO getByIdForUpdate(UUID id);

    @Select("""
            <script>
            SELECT * FROM kms_app
            <where>
                <if test="ownerId != null">AND owner_id = #{ownerId}</if>
            </where>
            ORDER BY created_at DESC, id
            </script>
            """)
    List<AppDO> listByOwnerId(@Param("ownerId") UUID ownerId);

    @Insert("""
            INSERT INTO kms_app (id, owner_id, name, description, state, created_at, updated_at)
            VALUES (#{id}, #{ownerId}, #{name}, #{description}, #{state}, #{createdAt}, #{updatedAt})
            """)
    int insertApp(AppDO row);

    @Update("""
            UPDATE kms_app
            SET name = #{name}, description = #{description}, state = #{state}, updated_at = #{updatedAt}
            WHERE id = #{id}
            """)
    int updateApp(AppDO row);

    @Update("UPDATE kms_app SET state = #{state}, updated_at = #{updatedAt} WHERE id = #{id}")
    int updateState(@Param("id") UUID id, @Param("state") String state, @Param("updatedAt") Instant updatedAt);
}
