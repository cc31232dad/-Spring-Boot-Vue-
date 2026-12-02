package com.agromall.user.infrastructure;

import com.agromall.user.domain.Role;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Set;

@Mapper
public interface RoleMapper extends BaseMapper<Role> {

    @Select("SELECT id FROM roles WHERE code = #{code} FOR UPDATE")
    Long lockRoleId(@Param("code") String code);

    @Select("""
            SELECT COUNT(*) FROM user_roles ur
            INNER JOIN users u ON u.id = ur.user_id
            WHERE ur.role_id = #{roleId}
            """)
    long countAssignedUsers(@Param("roleId") Long roleId);

    @Select("""
            SELECT r.code
            FROM roles r
            INNER JOIN user_roles ur ON ur.role_id = r.id
            WHERE ur.user_id = #{userId}
            ORDER BY r.code
            """)
    Set<String> selectCodesByUserId(@Param("userId") Long userId);
}
