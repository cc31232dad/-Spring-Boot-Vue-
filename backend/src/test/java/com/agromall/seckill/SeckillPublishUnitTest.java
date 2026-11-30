package com.agromall.seckill;

import com.agromall.platform.domain.PlatformInventory;
import com.agromall.platform.infrastructure.PlatformInventoryMapper;
import com.agromall.product.domain.Product;
import com.agromall.product.infrastructure.ProductMapper;
import com.agromall.seckill.application.SeckillRedisReservation;
import com.agromall.seckill.application.SeckillService;
import com.agromall.seckill.domain.SeckillActivity;
import com.agromall.seckill.infrastructure.SeckillActivityMapper;
import com.agromall.order.infrastructure.OrderItemMapper;
import com.agromall.order.infrastructure.OrderMapper;
import com.agromall.seckill.infrastructure.SeckillOrderMapper;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SeckillPublishUnitTest {
    @Test
    void repeatedPublishDoesNotReserveInventoryAgain() {
        var activities = mock(SeckillActivityMapper.class);
        var products = mock(ProductMapper.class);
        var redis = mock(SeckillRedisReservation.class);
        var orders = mock(OrderMapper.class);
        var items = mock(OrderItemMapper.class);
        var links = mock(SeckillOrderMapper.class);
        var inventory = mock(PlatformInventoryMapper.class);
        var activity = new SeckillActivity(); activity.setId(2L); activity.setProductId(8L); activity.setTotalStock(5);
        activity.setStatus("PUBLISHED"); activity.setLimitPerUser(1);
        var product = new Product(); product.setId(8L); product.setOwnerType("PLATFORM");
        when(activities.lockById(2L)).thenReturn(activity);
        when(products.selectById(8L)).thenReturn(product);
        when(inventory.reserveForActivity(8L, 5)).thenReturn(1);
        when(activities.markPublished(2L)).thenReturn(0);
        var service = new SeckillService(activities, products, redis, orders, items, links, inventory);
        try { service.publish(2L); } catch (RuntimeException ignored) { }
        verify(inventory,never()).reserveForActivity(anyLong(),anyInt());
        verifyNoInteractions(redis);
    }
}
