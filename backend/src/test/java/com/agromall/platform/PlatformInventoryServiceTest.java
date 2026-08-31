package com.agromall.platform;

import com.agromall.platform.application.PlatformInventoryService;
import com.agromall.platform.domain.PlatformInventory;
import com.agromall.platform.infrastructure.PlatformInventoryMapper;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class PlatformInventoryServiceTest {
    @Test
    void listsPlatformInventory() {
        var mapper = mock(PlatformInventoryMapper.class);
        var row = new PlatformInventory(); row.setPlatformProductId(3L); row.setAvailableStock(12);
        when(mapper.selectList(null)).thenReturn(List.of(row));
        var result = new PlatformInventoryService(mapper).list();
        assertThat(result).hasSize(1);
        assertThat(result.get(0).getPlatformProductId()).isEqualTo(3L);
    }
}
