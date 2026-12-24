/**
 * algorithm_policy 表 MyBatis 访问接口。
 */
package com.keyforge.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import com.keyforge.pojo.entity.AlgorithmPolicyDO;

public interface AlgorithmPolicyMapper {

    @Select("SELECT * FROM algorithm_policy ORDER BY algorithm")
    List<AlgorithmPolicyDO> listAll();

    @Select("SELECT * FROM algorithm_policy WHERE algorithm = #{algorithm}")
    AlgorithmPolicyDO getByAlgorithm(String algorithm);

    @Update("""
            UPDATE algorithm_policy
            SET enabled = #{enabled}, reason = #{reason}, updated_by = #{updatedBy}, updated_at = #{updatedAt}
            WHERE algorithm = #{algorithm}
            """)
    int updateAlgorithmPolicy(AlgorithmPolicyDO row);
}
