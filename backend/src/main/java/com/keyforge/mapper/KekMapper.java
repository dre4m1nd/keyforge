/**
 * kek 表 MyBatis 访问接口。
 */
package com.keyforge.mapper;

import com.keyforge.pojo.entity.KekRow;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Select;

public interface KekMapper {

    @Select("SELECT * FROM kek WHERE state = 'ACTIVE' ORDER BY version DESC")
    List<KekRow> active();

    @Select("SELECT * FROM kek WHERE version = #{version}")
    KekRow findByVersion(int version);

    @Insert("""
            INSERT INTO kek (version, wrapped_key, wrap_nonce, state, created_at, retired_at)
            VALUES (#{version}, #{wrappedKey}, #{wrapNonce}, #{state}, #{createdAt}, #{retiredAt})
            """)
    int insert(KekRow row);
}
