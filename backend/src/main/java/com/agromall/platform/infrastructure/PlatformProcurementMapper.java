package com.agromall.platform.infrastructure;

import com.agromall.platform.domain.PlatformProcurement;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface PlatformProcurementMapper extends BaseMapper<PlatformProcurement> {

    @Select("SELECT * FROM platform_procurement ORDER BY id DESC")
    List<PlatformProcurement> selectAllOrderByNewest();

    @Update("""
            UPDATE platform_procurement
            SET status = #{toStatus}
            WHERE id = #{id}
              AND status = #{fromStatus}
            """)
    int updateStatus(@Param("id") long id,
                     @Param("fromStatus") String fromStatus,
                     @Param("toStatus") String toStatus);
}
