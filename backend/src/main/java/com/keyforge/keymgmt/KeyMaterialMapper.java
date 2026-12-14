package com.keyforge.keymgmt;

import java.util.UUID;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Select;

public interface KeyMaterialMapper {

    @Select("SELECT * FROM key_material WHERE key_id = #{keyId}")
    KeyMaterialRow find(UUID keyId);

    @Insert("""
            INSERT INTO key_material (key_id, version, wrapped_material, wrap_kek_version,
                                      public_material, created_at)
            VALUES (#{keyId}, #{version}, #{wrappedMaterial}, #{wrapKekVersion},
                    #{publicMaterial}, #{createdAt})
            """)
    int insert(KeyMaterialRow row);

    @Delete("DELETE FROM key_material WHERE key_id = #{keyId}")
    int delete(UUID keyId);
}
