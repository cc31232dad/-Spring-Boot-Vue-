package com.agromall.seckill.infrastructure;

import com.agromall.seckill.domain.SeckillActivity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface SeckillActivityMapper extends BaseMapper<SeckillActivity> {
    @Select("SELECT * FROM seckill_activity WHERE id=#{id} FOR UPDATE")
    SeckillActivity lockById(@Param("id") Long id);
    @Select("SELECT COUNT(*) FROM seckill_activity WHERE product_id=#{productId} AND status='PUBLISHED' FOR UPDATE")
    long countPublishedForProduct(@Param("productId") Long productId);
    @Select("SELECT * FROM seckill_activity WHERE status = 'PUBLISHED' AND end_at <= #{now}")
    java.util.List<SeckillActivity> selectExpired(java.time.LocalDateTime now);

    @Update("UPDATE seckill_activity SET status = 'PUBLISHED',remaining_stock=total_stock WHERE id = #{activityId} AND status = 'DRAFT'")
    int markPublished(@Param("activityId") Long activityId);

    @Update("UPDATE seckill_activity SET status = 'ENDED',remaining_stock=0 WHERE id = #{activityId} AND status = 'PUBLISHED'")
    int markEnded(@Param("activityId") Long activityId);
    @Update("UPDATE seckill_activity SET status='CANCELLED',remaining_stock=0 WHERE id=#{id} AND status IN ('DRAFT','PUBLISHED')")
    int markCancelled(@Param("id") Long id);
    @Update("UPDATE seckill_activity SET remaining_stock=remaining_stock-1 WHERE id=#{id} AND status='PUBLISHED' AND remaining_stock>0")
    int deductRemaining(@Param("id") Long id);
    @Update("UPDATE seckill_activity SET remaining_stock=remaining_stock+#{q} WHERE id=#{id} AND status='PUBLISHED'")
    int restoreRemaining(@Param("id") Long id,@Param("q") int quantity);
}
