package com.agromall.platform.application;

import com.agromall.common.exception.BusinessException;
import com.agromall.common.exception.ErrorCode;
import com.agromall.platform.api.CreateProcurementRequest;
import com.agromall.platform.api.ProcurementView;
import com.agromall.platform.domain.PlatformInventory;
import com.agromall.platform.domain.PlatformProcurement;
import com.agromall.platform.domain.ProcurementStatus;
import com.agromall.platform.infrastructure.PlatformInventoryMapper;
import com.agromall.platform.infrastructure.PlatformProcurementMapper;
import com.agromall.product.domain.Product;
import com.agromall.product.infrastructure.ProductMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class ProcurementService {
    private final PlatformProcurementMapper mapper;
    private final ProductMapper products;
    private final PlatformFundService funds;
    private final PlatformInventoryMapper inventory;
    private final PlatformInventoryService inventoryService;

    public ProcurementService(PlatformProcurementMapper mapper, ProductMapper products, PlatformFundService funds,
                              PlatformInventoryMapper inventory, PlatformInventoryService inventoryService) {
        this.mapper = mapper;
        this.products = products;
        this.funds = funds;
        this.inventory = inventory;
        this.inventoryService = inventoryService;
    }

    public List<ProcurementView> listAll() {
        return mapper.selectAllOrderByNewest().stream().map(ProcurementView::from).toList();
    }

    public List<ProcurementView> listForFarmer(long farmerId) {
        return mapper.selectForFarmer(farmerId).stream().map(ProcurementView::from).toList();
    }

    @Transactional
    public ProcurementView create(long adminId, CreateProcurementRequest request) {
        if (request.farmerId() == null || request.sourceProductId() == null || request.quantity() <= 0
                || request.unitPrice() == null || request.unitPrice().signum() <= 0 || request.unitPrice().scale() > 2
                || request.deliveryDeadline() == null || !request.deliveryDeadline().isAfter(LocalDateTime.now())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        }
        Product source = products.selectById(request.sourceProductId());
        if (source == null) throw new BusinessException(ErrorCode.PRODUCT_NOT_FOUND);
        if (!Objects.equals(request.farmerId(), source.getFarmerId()) || !"FARMER".equals(source.getOwnerType())) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (!"ON_SALE".equals(source.getStatus()) || !"NORMAL".equals(source.getSaleMode())) {
            throw new BusinessException(ErrorCode.PRODUCT_UNAVAILABLE);
        }
        PlatformProcurement procurement = new PlatformProcurement();
        procurement.setProcurementNo("PO-" + UUID.randomUUID());
        procurement.setFarmerId(request.farmerId());
        procurement.setSourceProductId(request.sourceProductId());
        procurement.setQuantity(request.quantity());
        procurement.setUnitPrice(request.unitPrice());
        procurement.setTotalAmount(request.unitPrice().multiply(BigDecimal.valueOf(request.quantity())));
        procurement.setDeliveryDeadline(request.deliveryDeadline());
        procurement.setNote(request.note());
        procurement.setCreatedBy(adminId);
        procurement.setStatus(ProcurementStatus.PENDING_FARMER.name());
        mapper.insert(procurement);
        return detail(procurement.getId());
    }

    @Transactional
    public ProcurementView accept(long farmerId, long procurementId) {
        PlatformProcurement p = loadForFarmer(procurementId, farmerId, ProcurementStatus.PENDING_FARMER);
        if (products.deductFarmerStock(p.getSourceProductId(), farmerId, p.getQuantity()) != 1) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK);
        }
        funds.freeze(p.getTotalAmount(), p.getId(), farmerId);
        updateStatus(p.getId(), ProcurementStatus.PENDING_FARMER, ProcurementStatus.ACCEPTED);
        return detail(p.getId());
    }

    @Transactional
    public ProcurementView reject(long farmerId, long procurementId) {
        loadForFarmer(procurementId, farmerId, ProcurementStatus.PENDING_FARMER);
        updateStatus(procurementId, ProcurementStatus.PENDING_FARMER, ProcurementStatus.REJECTED);
        return detail(procurementId);
    }

    @Transactional
    public ProcurementView ship(long farmerId, long procurementId) {
        loadForFarmer(procurementId, farmerId, ProcurementStatus.ACCEPTED);
        updateStatus(procurementId, ProcurementStatus.ACCEPTED, ProcurementStatus.IN_TRANSIT);
        return detail(procurementId);
    }

    @Transactional
    public ProcurementView receive(long adminId, long procurementId) {
        PlatformProcurement p = requireById(procurementId);
        requireStatus(p, ProcurementStatus.IN_TRANSIT);
        // Lock the source row so concurrent first receipts cannot create duplicate platform products.
        Product source = products.selectByIdForUpdate(p.getSourceProductId());
        if (source == null) throw new BusinessException(ErrorCode.PRODUCT_NOT_FOUND);
        Product platformProduct = products.findPlatformProduct(1L, source.getId());
        if (platformProduct == null) {
            platformProduct = Product.createPlatformSeckill(source, 1L);
            products.insert(platformProduct);
            PlatformInventory row = new PlatformInventory();
            row.setPlatformProductId(platformProduct.getId());
            row.setAvailableStock(p.getQuantity());
            row.setActivityReservedStock(0);
            row.setOrderLockedStock(0);
            row.setVersion(0L);
            inventory.insert(row);
        } else if (inventory.receive(platformProduct.getId(), p.getQuantity()) != 1) {
            throw new BusinessException(ErrorCode.PLATFORM_FUND_OPERATION_INVALID);
        }
        p.setPlatformProductId(platformProduct.getId());
        p.setStatus(ProcurementStatus.RECEIVED.name());
        if (mapper.updateById(p) != 1) throw new BusinessException(ErrorCode.PLATFORM_FUND_OPERATION_INVALID);
        funds.settle(p.getTotalAmount(), p.getId(), adminId);
        inventoryService.recordLedger(platformProduct.getId(), "PROCUREMENT_RECEIVE", p.getQuantity(),
                "PROCUREMENT", p.getId(), adminId);
        return detail(procurementId);
    }

    @Transactional
    public ProcurementView cancel(long procurementId) {
        return cancel(procurementId, null);
    }

    @Transactional
    public ProcurementView cancel(long procurementId, Long adminId) {
        PlatformProcurement p = requireById(procurementId);
        if (ProcurementStatus.PENDING_FARMER.name().equals(p.getStatus())) {
            updateStatus(p.getId(), ProcurementStatus.PENDING_FARMER, ProcurementStatus.CANCELLED);
        } else if (ProcurementStatus.ACCEPTED.name().equals(p.getStatus())) {
            restore(p, adminId == null ? p.getCreatedBy() : adminId);
            updateStatus(p.getId(), ProcurementStatus.ACCEPTED, ProcurementStatus.CANCELLED);
        } else throw new BusinessException(ErrorCode.PLATFORM_FUND_OPERATION_INVALID);
        return detail(procurementId);
    }

    @Transactional
    public ProcurementView rejectReceipt(long adminId, long procurementId, String reason) {
        PlatformProcurement p = requireById(procurementId);
        requireStatus(p, ProcurementStatus.IN_TRANSIT);
        if (reason == null || reason.isBlank() || reason.length() > 255
                || mapper.rejectReceipt(procurementId, reason.trim()) != 1) {
            throw new BusinessException(ErrorCode.PLATFORM_FUND_OPERATION_INVALID);
        }
        return detail(procurementId);
    }

    @Transactional
    public ProcurementView confirmReturn(long farmerId, long procurementId) {
        PlatformProcurement p = loadForFarmer(procurementId, farmerId, ProcurementStatus.RETURNING);
        restore(p, farmerId);
        updateStatus(p.getId(), ProcurementStatus.RETURNING, ProcurementStatus.CANCELLED);
        return detail(procurementId);
    }

    private void restore(PlatformProcurement p, Long operatorId) {
        if (products.restoreStock(p.getSourceProductId(), p.getQuantity()) != 1) {
            throw new BusinessException(ErrorCode.PLATFORM_FUND_OPERATION_INVALID);
        }
        funds.release(p.getTotalAmount(), p.getId(), operatorId);
    }

    private ProcurementView detail(long id) { return ProcurementView.from(mapper.selectDetail(id)); }

    private PlatformProcurement requireById(long id) {
        PlatformProcurement p = mapper.selectByIdForUpdate(id);
        if (p == null) throw new BusinessException(ErrorCode.PLATFORM_FUND_OPERATION_INVALID);
        return p;
    }

    private PlatformProcurement loadForFarmer(long id, long farmerId, ProcurementStatus status) {
        PlatformProcurement p = requireById(id);
        if (!Objects.equals(p.getFarmerId(), farmerId)) throw new BusinessException(ErrorCode.FORBIDDEN);
        requireStatus(p, status);
        return p;
    }

    private void requireStatus(PlatformProcurement p, ProcurementStatus status) {
        if (!status.name().equals(p.getStatus())) throw new BusinessException(ErrorCode.PLATFORM_FUND_OPERATION_INVALID);
    }

    private void updateStatus(long id, ProcurementStatus from, ProcurementStatus to) {
        if (mapper.updateStatus(id, from.name(), to.name()) != 1) throw new BusinessException(ErrorCode.PLATFORM_FUND_OPERATION_INVALID);
    }
}
