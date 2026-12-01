package com.agromall.auth.infrastructure;

import com.agromall.auth.domain.PasswordResetToken;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface PasswordResetTokenMapper extends BaseMapper<PasswordResetToken> {
    @Select("SELECT * FROM password_reset_tokens WHERE token_hash = #{tokenHash} LIMIT 1")
    PasswordResetToken selectByHash(@Param("tokenHash") String tokenHash);

    @Update("UPDATE password_reset_tokens SET used_at = #{usedAt} WHERE user_id = #{userId} AND used_at IS NULL")
    int invalidateAllForUser(@Param("userId") Long userId, @Param("usedAt") LocalDateTime usedAt);

    @Update("UPDATE password_reset_tokens SET used_at = #{usedAt} WHERE id = #{id} AND used_at IS NULL")
    int markUsed(@Param("id") Long id, @Param("usedAt") LocalDateTime usedAt);
}
