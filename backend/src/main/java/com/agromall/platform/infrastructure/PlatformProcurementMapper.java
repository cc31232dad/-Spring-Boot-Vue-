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

    String DETAIL = "SELECT pp.*, p.name AS product_name, p.image_url AS product_image_url, COALESCE(NULLIF(u.real_name,''), NULLIF(u.nickname,''),u.username) AS farmer_name FROM platform_procurement pp LEFT JOIN product p ON p.id=pp.source_product_id LEFT JOIN users u ON u.id=pp.farmer_id ";

    @Select(DETAIL + "ORDER BY pp.id DESC")
    List<PlatformProcurement> selectAllOrderByNewest();

    @Select(DETAIL + "WHERE pp.farmer_id=#{farmerId} ORDER BY pp.id DESC")
    List<PlatformProcurement> selectForFarmer(@Param("farmerId") long farmerId);

    @Select(DETAIL + "WHERE pp.id=#{id}")
    PlatformProcurement selectDetail(@Param("id") long id);

    @Select("SELECT * FROM platform_procurement WHERE id=#{id} FOR UPDATE")
    PlatformProcurement selectByIdForUpdate(@Param("id") long id);

    @Update("UPDATE platform_procurement SET status='RETURNING', return_reason=#{reason} WHERE id=#{id} AND status='IN_TRANSIT'")
    int rejectReceipt(@Param("id") long id, @Param("reason") String reason);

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
