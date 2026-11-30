package com.agromall.platform.application;

import com.agromall.platform.domain.PlatformInventory;
import com.agromall.platform.infrastructure.PlatformInventoryMapper;
import com.agromall.platform.infrastructure.PlatformStockLedgerMapper;
import com.agromall.platform.domain.PlatformStockLedger;
import com.agromall.common.exception.BusinessException;
import com.agromall.common.exception.ErrorCode;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.agromall.platform.api.PlatformInventoryView;
import com.agromall.product.infrastructure.ProductMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class PlatformInventoryService {
    private final PlatformInventoryMapper mapper;
    @Autowired private PlatformStockLedgerMapper ledgerMapper;
    @Autowired private ProductMapper productMapper;
    public PlatformInventoryService(PlatformInventoryMapper mapper) { this.mapper = mapper; }
    public List<PlatformInventory> list() { return mapper.selectList(null); }
    public List<PlatformInventoryView> listViews() {
        return list().stream().map(stock -> {
            var product=productMapper.selectById(stock.getPlatformProductId());
            return new PlatformInventoryView(stock.getId(),stock.getPlatformProductId(),stock.getAvailableStock(),
                    stock.getActivityReservedStock(),stock.getOrderLockedStock(),stock.getVersion(),
                    product==null?null:product.getName(),product==null?null:product.getImageUrl());
        }).toList();
    }
    public List<PlatformStockLedger> ledger() {
        return ledgerMapper.selectList(new LambdaQueryWrapper<PlatformStockLedger>().orderByDesc(PlatformStockLedger::getId));
    }
    public List<PlatformStockLedger> ledger(Long productId) {
        return ledgerMapper.selectList(new LambdaQueryWrapper<PlatformStockLedger>()
                .eq(PlatformStockLedger::getPlatformProductId,productId).orderByDesc(PlatformStockLedger::getId));
    }
    public void recordLedger(Long productId, String type, int quantity, String referenceType, Long referenceId, Long operatorId) {
        if (quantity <= 0 || mapper.recordLedger(productId, type, quantity, referenceType, referenceId, operatorId) != 1) {
            throw new BusinessException(ErrorCode.INVALID_ORDER_STATUS);
        }
    }
}
