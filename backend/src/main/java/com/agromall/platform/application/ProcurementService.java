package com.agromall.platform.application;

import com.agromall.common.exception.BusinessException;
import com.agromall.common.exception.ErrorCode;
import com.agromall.platform.api.CreateProcurementRequest;
import com.agromall.platform.api.ProcurementView;
import com.agromall.platform.domain.PlatformProcurement;
import com.agromall.platform.domain.ProcurementStatus;
import com.agromall.platform.infrastructure.PlatformProcurementMapper;
import com.agromall.platform.infrastructure.PlatformInventoryMapper;
import com.agromall.product.infrastructure.ProductMapper;
import com.agromall.product.domain.Product;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;

@Service
public class ProcurementService {

    private final PlatformProcurementMapper mapper;
    private final ProductMapper products;
    private final PlatformFundService funds;
    private final PlatformInventoryMapper inventory;

    @Autowired
    public ProcurementService(PlatformProcurementMapper mapper, ProductMapper products, PlatformFundService funds,
                              PlatformInventoryMapper inventory) {
        this.mapper = mapper;
        this.products = products;
        this.funds = funds;
        this.inventory = inventory;
    }

    public ProcurementService(PlatformProcurementMapper mapper, ProductMapper products, PlatformFundService funds) {
        this(mapper, products, funds, null);
    }

    public List<ProcurementView> listAll() {
        return mapper.selectAllOrderByNewest().stream()
                .map(ProcurementView::from)
                .toList();
    }

    @Transactional
    public ProcurementView create(long adminId, CreateProcurementRequest request) {
        PlatformProcurement procurement = new PlatformProcurement();
        procurement.setProcurementNo("PO-" + UUID.randomUUID());
        procurement.setFarmerId(request.farmerId());
        procurement.setSourceProductId(request.sourceProductId());
        procurement.setQuantity(request.quantity());
        procurement.setUnitPrice(request.unitPrice());
        procurement.setTotalAmount(request.unitPrice().multiply(java.math.BigDecimal.valueOf(request.quantity())));
        procurement.setDeliveryDeadline(request.deliveryDeadline());
        procurement.setNote(request.note());
        procurement.setCreatedBy(adminId);
        procurement.setStatus(ProcurementStatus.PENDING_FARMER.name());
        mapper.insert(procurement);
        return ProcurementView.from(procurement);
    }

    @Transactional
    public ProcurementView accept(long farmerId, long procurementId) {
        PlatformProcurement procurement = loadForFarmer(procurementId, farmerId, ProcurementStatus.PENDING_FARMER);
        if (products.deductFarmerStock(procurement.getSourceProductId(), farmerId, procurement.getQuantity()) != 1) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK);
        }
        funds.freeze(procurement.getTotalAmount());
        updateStatus(procurement.getId(), ProcurementStatus.PENDING_FARMER, ProcurementStatus.ACCEPTED);
        return ProcurementView.from(mapper.selectById(procurement.getId()));
    }

    @Transactional
    public ProcurementView reject(long farmerId, long procurementId) {
        PlatformProcurement procurement = loadForFarmer(procurementId, farmerId, ProcurementStatus.PENDING_FARMER);
        updateStatus(procurement.getId(), ProcurementStatus.PENDING_FARMER, ProcurementStatus.REJECTED);
        return ProcurementView.from(mapper.selectById(procurement.getId()));
    }

    @Transactional
    public ProcurementView ship(long farmerId, long procurementId) {
        PlatformProcurement procurement = loadForFarmer(procurementId, farmerId, ProcurementStatus.ACCEPTED);
        updateStatus(procurement.getId(), ProcurementStatus.ACCEPTED, ProcurementStatus.IN_TRANSIT);
        return ProcurementView.from(mapper.selectById(procurement.getId()));
    }

    @Transactional
    public ProcurementView receive(long adminId, long procurementId) {
        PlatformProcurement procurement = requireById(procurementId);
        if (!ProcurementStatus.IN_TRANSIT.name().equals(procurement.getStatus())
                || mapper.updateStatus(procurementId, ProcurementStatus.IN_TRANSIT.name(), ProcurementStatus.RECEIVED.name()) != 1) {
            throw new BusinessException(ErrorCode.PLATFORM_FUND_OPERATION_INVALID);
        }
        procurement.setStatus(ProcurementStatus.RECEIVED.name());
        if (inventory != null) {
            var source = products.selectById(procurement.getSourceProductId());
            if (source != null) {
                Long platformProductId = procurement.getPlatformProductId();
                if (platformProductId == null) {
                    var platformProduct = Product.createPlatformSeckill(source, 1L);
                    products.insert(platformProduct);
                    platformProductId = platformProduct.getId();
                    var row = new com.agromall.platform.domain.PlatformInventory();
                    row.setPlatformProductId(platformProductId);
                    row.setAvailableStock(procurement.getQuantity());
                    row.setActivityReservedStock(0);
                    row.setOrderLockedStock(0);
                    row.setVersion(0L);
                    inventory.insert(row);
                    procurement.setPlatformProductId(platformProductId);
                    mapper.updateById(procurement);
                } else {
                    inventory.receive(platformProductId, procurement.getQuantity());
                }
                funds.settle(procurement.getTotalAmount());
            }
        }
        return ProcurementView.from(procurement);
    }

    @Transactional
    public ProcurementView cancel(long procurementId) {
        PlatformProcurement procurement = requireById(procurementId);
        if (ProcurementStatus.PENDING_FARMER.name().equals(procurement.getStatus())) {
            updateStatus(procurement.getId(), ProcurementStatus.PENDING_FARMER, ProcurementStatus.CANCELLED);
        } else if (ProcurementStatus.ACCEPTED.name().equals(procurement.getStatus())) {
            products.restoreStock(procurement.getSourceProductId(), procurement.getQuantity());
            funds.release(procurement.getTotalAmount());
            updateStatus(procurement.getId(), ProcurementStatus.ACCEPTED, ProcurementStatus.CANCELLED);
        } else {
            throw new BusinessException(ErrorCode.PLATFORM_FUND_OPERATION_INVALID);
        }
        return ProcurementView.from(mapper.selectById(procurement.getId()));
    }

    private PlatformProcurement requireById(long procurementId) {
        PlatformProcurement procurement = mapper.selectById(procurementId);
        if (procurement == null) {
            throw new BusinessException(ErrorCode.PLATFORM_FUND_OPERATION_INVALID);
        }
        return procurement;
    }

    private PlatformProcurement loadForFarmer(long procurementId, long farmerId, ProcurementStatus expectedStatus) {
        PlatformProcurement procurement = requireById(procurementId);
        if (!procurement.getFarmerId().equals(farmerId) || !expectedStatus.name().equals(procurement.getStatus())) {
            throw new BusinessException(ErrorCode.PLATFORM_FUND_OPERATION_INVALID);
        }
        return procurement;
    }

    private void updateStatus(long procurementId, ProcurementStatus from, ProcurementStatus to) {
        if (mapper.updateStatus(procurementId, from.name(), to.name()) != 1) {
            throw new BusinessException(ErrorCode.PLATFORM_FUND_OPERATION_INVALID);
        }
    }
}
