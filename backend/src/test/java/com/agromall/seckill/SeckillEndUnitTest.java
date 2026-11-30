package com.agromall.seckill;

import com.agromall.order.infrastructure.OrderItemMapper;
import com.agromall.order.infrastructure.OrderMapper;
import com.agromall.platform.domain.PlatformInventory;
import com.agromall.platform.infrastructure.PlatformInventoryMapper;
import com.agromall.product.infrastructure.ProductMapper;
import com.agromall.seckill.application.SeckillRedisReservation;
import com.agromall.seckill.application.SeckillService;
import com.agromall.seckill.domain.SeckillActivity;
import com.agromall.seckill.infrastructure.SeckillActivityMapper;
import com.agromall.seckill.infrastructure.SeckillOrderMapper;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SeckillEndUnitTest {
    @Test
    void endReleasesOnlyUnsoldActivityStock() {
        var activities = mock(SeckillActivityMapper.class);
        var products = mock(ProductMapper.class);
        var redis = mock(SeckillRedisReservation.class);
        var orders = mock(OrderMapper.class);
        var items = mock(OrderItemMapper.class);
        var links = mock(SeckillOrderMapper.class);
        var inventory = mock(PlatformInventoryMapper.class);
        var activity = new SeckillActivity(); activity.setId(2L); activity.setProductId(8L); activity.setTotalStock(5);
        activity.setStatus("PUBLISHED"); activity.setRemainingStock(3);
        var stock = new PlatformInventory(); stock.setActivityReservedStock(3);
        when(activities.lockById(2L)).thenReturn(activity);
        when(activities.markEnded(2L)).thenReturn(1);
        when(inventory.findByProductId(8L)).thenReturn(stock);
        when(inventory.releaseActivity(8L,3)).thenReturn(1);
        when(inventory.recordLedger(anyLong(),anyString(),anyInt(),anyString(),anyLong(),isNull())).thenReturn(1);
        var service = new SeckillService(activities, products, redis, orders, items, links, inventory);
        service.end(2L);
        verify(inventory).releaseActivity(8L, 3);
    }
}
