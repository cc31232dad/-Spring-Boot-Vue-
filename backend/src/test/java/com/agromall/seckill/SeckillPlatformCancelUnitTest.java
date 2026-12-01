package com.agromall.seckill;

import com.agromall.order.infrastructure.OrderItemMapper;
import com.agromall.order.infrastructure.OrderMapper;
import com.agromall.platform.infrastructure.PlatformInventoryMapper;
import com.agromall.product.infrastructure.ProductMapper;
import com.agromall.seckill.application.SeckillRedisReservation;
import com.agromall.seckill.application.SeckillService;
import com.agromall.seckill.domain.SeckillActivity;
import com.agromall.seckill.domain.SeckillOrder;
import com.agromall.seckill.infrastructure.SeckillActivityMapper;
import com.agromall.seckill.infrastructure.SeckillOrderMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SeckillPlatformCancelUnitTest {
    @Test
    void cancelUsesPendingShipmentOrderTransition() {
        var activities = mock(SeckillActivityMapper.class);
        var products = mock(ProductMapper.class);
        var reservation = mock(SeckillRedisReservation.class);
        var orders = mock(OrderMapper.class);
        var items = mock(OrderItemMapper.class);
        var seckillOrders = mock(SeckillOrderMapper.class);
        var inventory = mock(PlatformInventoryMapper.class);
        var link = new SeckillOrder(); link.setActivityId(4L); link.setOrderId(9L); link.setBuyerId(2L); link.setQuantity(1);
        var activity = new SeckillActivity(); activity.setId(4L); activity.setProductId(8L);
        activity.setStatus("PUBLISHED"); activity.setEndAt(LocalDateTime.now().plusMinutes(5));
        activity.setRemainingStock(4);
        when(seckillOrders.selectOne(any())).thenReturn(link);
        when(orders.markCancelledIfPending(9L)).thenReturn(1);
        when(activities.lockById(4L)).thenReturn(activity);
        when(inventory.restoreToActivity(8L,1)).thenReturn(1);
        when(activities.restoreRemaining(4L,1)).thenReturn(1);
        when(inventory.recordLedger(anyLong(),anyString(),anyInt(),anyString(),anyLong(),anyLong())).thenReturn(1);
        new SeckillService(activities, products, reservation, orders, items, seckillOrders, inventory).cancel(4L, 2L);
        verify(orders).markCancelledIfPending(9L);
        verify(inventory).restoreToActivity(8L, 1);
        verify(reservation).releaseOrRestore(4L,5);
    }

    @Test
    void cancelAfterActivityEndReturnsStockToAvailablePool() {
        var activities = mock(SeckillActivityMapper.class);
        var products = mock(ProductMapper.class);
        var reservation = mock(SeckillRedisReservation.class);
        var orders = mock(OrderMapper.class);
        var items = mock(OrderItemMapper.class);
        var seckillOrders = mock(SeckillOrderMapper.class);
        var inventory = mock(PlatformInventoryMapper.class);
        var link = new SeckillOrder(); link.setActivityId(4L); link.setOrderId(9L); link.setBuyerId(2L); link.setQuantity(1);
        var activity = new SeckillActivity(); activity.setId(4L); activity.setProductId(8L);
        activity.setStatus("ENDED"); activity.setEndAt(LocalDateTime.now().minusMinutes(1));
        when(seckillOrders.selectOne(any())).thenReturn(link);
        when(orders.markCancelledIfPending(9L)).thenReturn(1);
        when(activities.lockById(4L)).thenReturn(activity);
        when(inventory.restoreToAvailable(8L,1)).thenReturn(1);
        when(inventory.recordLedger(anyLong(),anyString(),anyInt(),anyString(),anyLong(),anyLong())).thenReturn(1);

        new SeckillService(activities, products, reservation, orders, items, seckillOrders, inventory).cancel(4L, 2L);

        verify(inventory).restoreToAvailable(8L, 1);
        verify(inventory, never()).restoreToActivity(anyLong(), anyInt());
        verifyNoInteractions(reservation);
    }
}
