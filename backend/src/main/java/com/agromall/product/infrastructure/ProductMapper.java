package com.agromall.product.infrastructure;

import com.agromall.product.domain.Product;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ProductMapper extends BaseMapper<Product> {
    @Select("SELECT * FROM product WHERE id=#{id} FOR UPDATE")
    Product selectByIdForUpdate(@Param("id") Long id);
    @Select("SELECT * FROM product WHERE platform_business_id=#{businessId} AND source_product_id=#{sourceProductId} AND sale_mode='SECKILL_ONLY' LIMIT 1")
    Product findPlatformProduct(@Param("businessId") Long businessId, @Param("sourceProductId") Long sourceProductId);
    @Update("UPDATE product SET stock = stock - #{quantity} WHERE id = #{productId} AND status = 'ON_SALE' AND stock >= #{quantity}")
    int deductStock(@Param("productId") Long productId, @Param("quantity") int quantity);

    @Update("UPDATE product SET stock = stock + #{quantity} WHERE id = #{productId}")
    int restoreStock(@Param("productId") Long productId, @Param("quantity") int quantity);

    @Update("UPDATE product SET stock = stock - #{quantity} WHERE id = #{productId} AND farmer_id = #{farmerId} AND owner_type = 'FARMER' AND status = 'ON_SALE' AND stock >= #{quantity}")
    int deductFarmerStock(@Param("productId") Long productId, @Param("farmerId") Long farmerId, @Param("quantity") int quantity);

    @Select("SELECT COALESCE(SUM(oi.quantity), 0) FROM order_items oi INNER JOIN orders o ON o.id = oi.order_id WHERE oi.product_id = #{productId} AND o.status IN ('PENDING_SHIPMENT', 'SHIPPED', 'COMPLETED')")
    long selectSoldCount(@Param("productId") Long productId);
}
