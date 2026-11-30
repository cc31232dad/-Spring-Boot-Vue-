package com.agromall.seckill;

import com.agromall.order.api.OrderView;
import com.agromall.order.infrastructure.*;
import com.agromall.platform.infrastructure.PlatformInventoryMapper;
import com.agromall.product.domain.Product;
import com.agromall.product.infrastructure.ProductMapper;
import com.agromall.seckill.application.*;
import com.agromall.seckill.domain.SeckillActivity;
import com.agromall.seckill.infrastructure.*;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class SeckillConsistencyUnitTest {
    @Test
    void inventoryTransitionsHaveTransactionBoundaries() throws Exception {
        for (String method : new String[]{"publish", "end"}) {
            assertThat(SeckillService.class.getMethod(method, Long.class).getAnnotation(Transactional.class))
                    .as(method).isNotNull();
        }
    }

    @Test
    void orderResponseIncludesSellerOwnership() {
        assertThat(Arrays.stream(OrderView.class.getRecordComponents()).map(c -> c.getName()))
                .contains("sellerType", "platformBusinessId");
    }

    @Test
    void activityResponseIncludesProductAndActualRemainingStock() {
        var activities = mock(SeckillActivityMapper.class);
        var products = mock(ProductMapper.class);
        var product = new Product(); product.setId(8L); product.setName("平台苹果");
        product.setImageUrl("/uploads/apple.png"); product.setPrice(BigDecimal.TEN);
        when(products.selectById(8L)).thenReturn(product);
        var activity = SeckillActivity.draft(8L, null, BigDecimal.ONE, 5, 1,
                LocalDateTime.now(), LocalDateTime.now().plusHours(1)); activity.setId(2L);
        var service = new SeckillService(activities, products, mock(SeckillRedisReservation.class),
                mock(OrderMapper.class), mock(OrderItemMapper.class), mock(SeckillOrderMapper.class),
                mock(PlatformInventoryMapper.class));
        var view = service.toView(activity);
        assertThat(Arrays.stream(view.getClass().getRecordComponents()).map(c -> c.getName()))
                .contains("productName", "imageUrl", "originalPrice", "remainingStock", "sellerType");
    }
}
