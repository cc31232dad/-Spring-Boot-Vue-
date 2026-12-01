package com.agromall.admin.infrastructure;

import com.agromall.admin.domain.DailySales;
import com.agromall.admin.domain.FarmerSales;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.List;

@Mapper
public interface AdminStatisticsMapper {
    String PAID = "'PENDING_SHIPMENT', 'SHIPPED', 'COMPLETED'";

    @Select("SELECT COALESCE(SUM(total_amount), 0) FROM orders WHERE status IN (" + PAID + ")")
    BigDecimal totalSalesAmount();

    @Select("SELECT COALESCE(SUM(oi.quantity), 0) FROM order_items oi INNER JOIN orders o ON o.id = oi.order_id WHERE o.status IN (" + PAID + ")")
    Long totalSalesQuantity();

    @Select("SELECT COUNT(*) FROM orders WHERE status IN (" + PAID + ")")
    Long paidOrderCount();

    @Select("SELECT DATE_FORMAT(o.paid_at, '%Y-%m-%d') AS day, COALESCE(SUM(oi.quantity), 0) AS salesQuantity, COALESCE(SUM(oi.subtotal), 0) AS salesAmount FROM orders o INNER JOIN order_items oi ON oi.order_id = o.id WHERE o.status IN (" + PAID + ") AND o.paid_at >= DATE_SUB(CURDATE(), INTERVAL 13 DAY) GROUP BY DATE_FORMAT(o.paid_at, '%Y-%m-%d') ORDER BY day DESC")
    List<DailySales> dailySales();

    @Select("SELECT o.farmer_id AS farmerId, u.username AS farmerName, COALESCE(SUM(oi.quantity), 0) AS salesQuantity, COALESCE(SUM(oi.subtotal), 0) AS salesAmount FROM orders o INNER JOIN users u ON u.id = o.farmer_id INNER JOIN order_items oi ON oi.order_id = o.id WHERE o.farmer_id IS NOT NULL AND o.status IN (" + PAID + ") GROUP BY o.farmer_id, u.username ORDER BY salesQuantity DESC, salesAmount DESC LIMIT 10")
    List<FarmerSales> farmerRanking();
}
