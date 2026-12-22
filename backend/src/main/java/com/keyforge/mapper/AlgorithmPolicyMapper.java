/**
 * algorithm_policy 表 MyBatis 访问接口。
 */
package com.keyforge.mapper;

import com.keyforge.pojo.entity.AlgorithmPolicyRow;
import java.util.List;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface AlgorithmPolicyMapper {

    @Select("SELECT * FROM algorithm_policy ORDER BY algorithm")
    List<AlgorithmPolicyRow> findAll();

    @Select("SELECT * FROM algorithm_policy WHERE algorithm = #{algorithm}")
    AlgorithmPolicyRow find(String algorithm);

    @Update("""
            UPDATE algorithm_policy
            SET enabled = #{enabled}, reason = #{reason}, updated_by = #{updatedBy}, updated_at = #{updatedAt}
            WHERE algorithm = #{algorithm}
            """)
    int update(AlgorithmPolicyRow row);
}
