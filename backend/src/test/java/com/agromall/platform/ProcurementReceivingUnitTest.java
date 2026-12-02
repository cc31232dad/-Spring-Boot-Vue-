package com.agromall.platform;

import com.agromall.platform.application.PlatformFundService;
import com.agromall.platform.application.ProcurementService;
import com.agromall.platform.domain.PlatformProcurement;
import com.agromall.platform.domain.ProcurementStatus;
import com.agromall.platform.infrastructure.PlatformProcurementMapper;
import com.agromall.platform.infrastructure.PlatformInventoryMapper;
import com.agromall.platform.application.PlatformInventoryService;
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
        when(mapper.selectByIdForUpdate(7L)).thenReturn(procurement);
        when(mapper.selectDetail(7L)).thenReturn(procurement);
        when(mapper.updateById(procurement)).thenReturn(1);
        Product source = new Product(); source.setId(3L);
        Product platform = new Product(); platform.setId(11L);
        when(products.selectByIdForUpdate(3L)).thenReturn(source);
        when(products.findPlatformProduct(1L,3L)).thenReturn(platform);
        var inventory = mock(PlatformInventoryMapper.class);
        when(inventory.receive(11L,4)).thenReturn(1);
        var inventoryService = mock(PlatformInventoryService.class);

        var service = new ProcurementService(mapper, products, funds, inventory, inventoryService,
                mock(com.agromall.platform.infrastructure.PlatformProcurementEventMapper.class),
                mock(com.agromall.platform.infrastructure.PlatformStockLedgerMapper.class));
        var result = service.receive(9L, 7L);

        assertThat(result.status()).isEqualTo(ProcurementStatus.RECEIVED.name());
        verify(funds).settle(procurement.getTotalAmount(),7L,9L);
        verify(inventoryService).recordLedger(11L,"PROCUREMENT_RECEIVE",4,"PROCUREMENT",7L,9L);
        verify(products,never()).deductStock(anyLong(),anyInt());
    }
}
