package com.agromall.seckill.infrastructure;

import com.agromall.seckill.domain.SeckillRushRequest;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface SeckillRushRequestMapper extends BaseMapper<SeckillRushRequest> {
    @Select("SELECT * FROM seckill_rush_requests WHERE request_id=#{requestId}")
    SeckillRushRequest findByRequestId(@Param("requestId") String requestId);

    @Select("SELECT * FROM seckill_rush_requests WHERE request_id=#{requestId} FOR UPDATE")
    SeckillRushRequest lockByRequestId(@Param("requestId") String requestId);

    @Select("SELECT * FROM seckill_rush_requests WHERE activity_id=#{activityId} AND buyer_id=#{buyerId} ORDER BY id DESC LIMIT 1")
    SeckillRushRequest findLatest(@Param("activityId") Long activityId, @Param("buyerId") Long buyerId);

    @Select("SELECT * FROM seckill_rush_requests WHERE status='PENDING' AND next_retry_at<=#{now} ORDER BY id LIMIT #{limit}")
    List<SeckillRushRequest> selectPublishable(@Param("now") LocalDateTime now, @Param("limit") int limit);

    @Update("UPDATE seckill_rush_requests SET status='QUEUED' WHERE request_id=#{requestId} AND status='PENDING'")
    int markQueued(@Param("requestId") String requestId);

    @Update("UPDATE seckill_rush_requests SET status='SUCCESS',order_id=#{orderId},failure_reason=NULL WHERE request_id=#{requestId} AND status IN ('PENDING','QUEUED')")
    int markSuccess(@Param("requestId") String requestId, @Param("orderId") Long orderId);

    @Update("UPDATE seckill_rush_requests SET status='FAILED',failure_reason=#{reason} WHERE request_id=#{requestId} AND status IN ('PENDING','QUEUED')")
    int markFailed(@Param("requestId") String requestId, @Param("reason") String reason);

    @Update("UPDATE seckill_rush_requests SET publish_attempts=publish_attempts+1,next_retry_at=#{nextRetryAt} WHERE request_id=#{requestId} AND status='PENDING'")
    int markPublishRetry(@Param("requestId") String requestId, @Param("nextRetryAt") LocalDateTime nextRetryAt);
}
