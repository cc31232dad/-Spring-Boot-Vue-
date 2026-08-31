package com.agromall.platform.application;

import com.agromall.platform.domain.PlatformInventory;
import com.agromall.platform.infrastructure.PlatformInventoryMapper;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class PlatformInventoryService {
    private final PlatformInventoryMapper mapper;
    public PlatformInventoryService(PlatformInventoryMapper mapper) { this.mapper = mapper; }
    public List<PlatformInventory> list() { return mapper.selectList(null); }
}
