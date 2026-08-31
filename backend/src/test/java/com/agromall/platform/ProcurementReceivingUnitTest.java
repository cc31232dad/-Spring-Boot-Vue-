package com.agromall.platform;

import com.agromall.platform.application.PlatformFundService;
import com.agromall.platform.application.ProcurementService;
import com.agromall.platform.domain.PlatformProcurement;
import com.agromall.platform.domain.ProcurementStatus;
import com.agromall.platform.infrastructure.PlatformProcurementMapper;
import com.agromall.product.domain.Product;
import com.agromall.product.infrastructure.ProductMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProcurementReceivingUnitTest {
    @Test
    void receiveTransitionsInTransitProcurement() {
        var mapper = mock(PlatformProcurementMapper.class);
        var products = mock(ProductMapper.class);
        var funds = mock(PlatformFundService.class);
        var procurement = new PlatformProcurement();
        procurement.setId(7L);
        procurement.setStatus(ProcurementStatus.IN_TRANSIT.name());
        procurement.setSourceProductId(3L);
        procurement.setQuantity(4);
        procurement.setTotalAmount(new java.math.BigDecimal("20.00"));
        when(mapper.selectById(7L)).thenReturn(procurement);
        when(mapper.updateStatus(7L, "IN_TRANSIT", "RECEIVED")).thenReturn(1);

        var service = new ProcurementService(mapper, products, funds);
        var result = service.receive(9L, 7L);

        assertThat(result.status()).isEqualTo(ProcurementStatus.RECEIVED.name());
        verify(mapper).updateStatus(7L, "IN_TRANSIT", "RECEIVED");
    }
}
