package com.agromall.seckill;

import com.agromall.platform.domain.PlatformInventory;
import com.agromall.platform.infrastructure.PlatformInventoryMapper;
import com.agromall.product.domain.Product;
import com.agromall.product.infrastructure.ProductMapper;
import com.agromall.order.infrastructure.OrderItemMapper;
import com.agromall.order.infrastructure.OrderMapper;
import com.agromall.seckill.application.SeckillRedisReservation;
import com.agromall.seckill.application.SeckillService;
import com.agromall.seckill.infrastructure.SeckillActivityMapper;
import com.agromall.seckill.infrastructure.SeckillOrderMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SeckillActivityCreationUnitTest {
    @Test
    void rejectsUnsupportedLimitPerUser() {
        var activities = mock(SeckillActivityMapper.class);
        var products = mock(ProductMapper.class);
        var reservation = mock(SeckillRedisReservation.class);
        var orders = mock(OrderMapper.class);
        var items = mock(OrderItemMapper.class);
        var links = mock(SeckillOrderMapper.class);
        var inventory = mock(PlatformInventoryMapper.class);
        var product = new Product();
        product.setId(8L);
        product.setOwnerType("PLATFORM");
        product.setSaleMode("SECKILL_ONLY");
        var stock = new PlatformInventory();
        stock.setAvailableStock(10);
        when(products.selectById(8L)).thenReturn(product);
        when(inventory.findByProductId(8L)).thenReturn(stock);

        assertThatThrownBy(() -> new SeckillService(activities, products, reservation, orders, items, links, inventory)
                .createActivity(1L, true, 8L, BigDecimal.ONE, 5, 3,
                        LocalDateTime.now().plusMinutes(5), LocalDateTime.now().plusHours(1)))
                .isInstanceOf(com.agromall.common.exception.BusinessException.class);
    }
}
