package com.agromall.platform.infrastructure;
import com.agromall.platform.domain.PlatformInventory; import com.baomidou.mybatisplus.core.mapper.BaseMapper; import org.apache.ibatis.annotations.*;
@Mapper public interface PlatformInventoryMapper extends BaseMapper<PlatformInventory> {
 @Select("SELECT * FROM platform_inventory WHERE platform_product_id=#{productId}") PlatformInventory findByProductId(@Param("productId") long productId);
 @Update("UPDATE platform_inventory SET available_stock=available_stock+#{q}, version=version+1 WHERE platform_product_id=#{id}") int receive(@Param("id") long id,@Param("q") int q);
 @Update("UPDATE platform_inventory SET available_stock=available_stock-#{q}, activity_reserved_stock=activity_reserved_stock+#{q}, version=version+1 WHERE platform_product_id=#{id} AND available_stock>=#{q}") int reserveForActivity(@Param("id") long id,@Param("q") int q);
 @Update("UPDATE platform_inventory SET activity_reserved_stock=activity_reserved_stock-#{q}, order_locked_stock=order_locked_stock+#{q}, version=version+1 WHERE platform_product_id=#{id} AND activity_reserved_stock>=#{q}") int lockForOrder(@Param("id") long id,@Param("q") int q);
 @Update("UPDATE platform_inventory SET order_locked_stock=order_locked_stock-#{q}, activity_reserved_stock=activity_reserved_stock+#{q}, version=version+1 WHERE platform_product_id=#{id} AND order_locked_stock>=#{q}") int restoreToActivity(@Param("id") long id,@Param("q") int q);
 @Update("UPDATE platform_inventory SET order_locked_stock=order_locked_stock-#{q}, available_stock=available_stock+#{q}, version=version+1 WHERE platform_product_id=#{id} AND order_locked_stock>=#{q}") int restoreToAvailable(@Param("id") long id,@Param("q") int q);
 @Update("UPDATE platform_inventory SET activity_reserved_stock=activity_reserved_stock-#{q}, available_stock=available_stock+#{q}, version=version+1 WHERE platform_product_id=#{id} AND activity_reserved_stock>=#{q}") int releaseActivity(@Param("id") long id,@Param("q") int q);
 @Update("UPDATE platform_inventory SET order_locked_stock=order_locked_stock-#{q}, version=version+1 WHERE platform_product_id=#{id} AND order_locked_stock>=#{q}") int ship(@Param("id") long id,@Param("q") int q);
}
