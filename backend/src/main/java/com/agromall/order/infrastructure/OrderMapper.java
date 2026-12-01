package com.agromall.order.infrastructure;

import com.agromall.order.domain.Order;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface OrderMapper extends BaseMapper<Order> {
    @Select("SELECT * FROM orders WHERE id=#{orderId} FOR UPDATE")
    Order selectByIdForUpdate(@Param("orderId") Long orderId);

    @Update("UPDATE orders SET status = 'CANCELLED' WHERE id = #{orderId} AND status = 'PENDING_SHIPMENT'")
    int markCancelledIfPending(@Param("orderId") Long orderId);

    @Update("UPDATE orders SET status = 'CANCELLED' WHERE id = #{orderId} AND status = 'PENDING_PAYMENT'")
    int markCancelledIfAwaitingPayment(@Param("orderId") Long orderId);

    @Update("UPDATE orders SET status = 'PENDING_SHIPMENT', paid_at = COALESCE(paid_at, NOW()) WHERE id = #{orderId} AND status = 'PENDING_PAYMENT'")
    int markPendingShipmentIfAwaitingPayment(@Param("orderId") Long orderId);

    @Update("UPDATE orders SET status = 'COMPLETED', completed_at = NOW() WHERE id = #{orderId} AND status = 'SHIPPED'")
    int markCompletedIfShipped(@Param("orderId") Long orderId);

    @Update("UPDATE orders SET status = 'SHIPPED', carrier = #{carrier}, tracking_no = #{trackingNo}, shipped_at = NOW() WHERE id = #{orderId} AND status = 'PENDING_SHIPMENT' AND NOT EXISTS (SELECT 1 FROM after_sales a WHERE a.order_id=#{orderId} AND a.type='REFUND' AND a.status='PENDING_REVIEW')")
    int markShippedIfPending(@Param("orderId") Long orderId, @Param("carrier") String carrier, @Param("trackingNo") String trackingNo);

    @Update("UPDATE orders SET status = 'REFUNDED', refunded_at = NOW() WHERE id = #{orderId} AND status = #{expectedStatus}")
    int markRefunded(@Param("orderId") Long orderId, @Param("expectedStatus") String expectedStatus);
}
