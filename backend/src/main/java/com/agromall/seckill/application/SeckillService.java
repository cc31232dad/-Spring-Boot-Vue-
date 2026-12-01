package com.agromall.seckill.application;

import com.agromall.common.exception.BusinessException;
import com.agromall.common.exception.ErrorCode;
import com.agromall.order.api.*;
import com.agromall.order.domain.*;
import com.agromall.order.infrastructure.*;
import com.agromall.platform.infrastructure.PlatformInventoryMapper;
import com.agromall.product.domain.Product;
import com.agromall.product.infrastructure.ProductMapper;
import com.agromall.seckill.api.*;
import com.agromall.seckill.domain.*;
import com.agromall.seckill.infrastructure.*;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class SeckillService {
    private final SeckillActivityMapper activityMapper;
    private final ProductMapper productMapper;
    private final SeckillRedisReservation reservation;
    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final SeckillOrderMapper seckillOrderMapper;
    private final PlatformInventoryMapper inventory;
    @Autowired private PlatformTransactionManager transactionManager;

    public SeckillService(SeckillActivityMapper activityMapper, ProductMapper productMapper,
                          SeckillRedisReservation reservation, OrderMapper orderMapper,
                          OrderItemMapper orderItemMapper, SeckillOrderMapper seckillOrderMapper,
                          PlatformInventoryMapper inventory) {
        this.activityMapper=activityMapper; this.productMapper=productMapper; this.reservation=reservation;
        this.orderMapper=orderMapper; this.orderItemMapper=orderItemMapper;
        this.seckillOrderMapper=seckillOrderMapper; this.inventory=inventory;
    }

    public SeckillActivity createActivity(Long actor, Long product, BigDecimal price, int stock,
                                          LocalDateTime start, LocalDateTime end) {
        return createActivity(actor, false, product, price, stock, 1, start, end);
    }
    public SeckillActivity createActivity(Long actor, boolean admin, Long product, BigDecimal price, int stock,
                                          LocalDateTime start, LocalDateTime end) {
        return createActivity(actor, admin, product, price, stock, 1, start, end);
    }
    public SeckillActivity createActivity(Long actor, boolean admin, Long productId, BigDecimal price, int stock,
                                          int limit, LocalDateTime start, LocalDateTime end) {
        Product product=productMapper.selectById(productId);
        if (!admin || !platformProduct(product)) throw new BusinessException(ErrorCode.SECKILL_NOT_PUBLISHABLE);
        if (price==null || price.signum()<0 || stock<=0 || limit!=1 || start==null || end==null
                || !start.isAfter(LocalDateTime.now()) || !end.isAfter(start)) {
            throw new BusinessException(ErrorCode.SECKILL_NOT_PUBLISHABLE);
        }
        var platformInventory=inventory.findByProductId(productId);
        if (platformInventory==null || platformInventory.getAvailableStock()==null || stock>platformInventory.getAvailableStock())
            throw new BusinessException(ErrorCode.SECKILL_NOT_PUBLISHABLE);
        var activity=SeckillActivity.draft(productId,null,price,stock,1,start,end);
        activity.setPlatformBusinessId(product.getPlatformBusinessId()==null?1L:product.getPlatformBusinessId());
        activityMapper.insert(activity);
        return activity;
    }

    @Transactional
    public void publish(Long id) {
        var activity=locked(id);
        var product=productMapper.selectById(activity.getProductId());
        if (!platformProduct(product) || !"DRAFT".equals(activity.getStatus()) || activity.getLimitPerUser()!=1
                || activity.getEndAt()==null || !activity.getEndAt().isAfter(LocalDateTime.now())) {
            throw new BusinessException(ErrorCode.SECKILL_NOT_PUBLISHABLE);
        }
        inventory.lockByProductId(activity.getProductId());
        if (activityMapper.countPublishedForProduct(activity.getProductId())>0
                || inventory.reserveForActivity(activity.getProductId(),activity.getTotalStock())!=1
                || activityMapper.markPublished(id)!=1) {
            throw new BusinessException(ErrorCode.SECKILL_NOT_PUBLISHABLE);
        }
        ledger(activity.getProductId(),"ACTIVITY_RESERVE",activity.getTotalStock(),"SECKILL_ACTIVITY",id,null);
        beforeCommit(() -> reservation.warmStock(id,activity.getTotalStock()), () -> reconcileRedis(id,null));
    }

    @Transactional
    public void end(Long id) { finish(id,false); }

    @Transactional
    public void cancelActivity(Long id) { finish(id,true); }

    private void finish(Long id, boolean cancel) {
        var activity=locked(id);
        if ("CANCELLED".equals(activity.getStatus()) || "ENDED".equals(activity.getStatus())) return;
        boolean published="PUBLISHED".equals(activity.getStatus());
        if (!published && !(cancel && "DRAFT".equals(activity.getStatus())))
            throw new BusinessException(ErrorCode.SECKILL_NOT_PUBLISHABLE);
        inventory.lockByProductId(activity.getProductId());
        int remaining=activity.getRemainingStock();
        if ((cancel?activityMapper.markCancelled(id):activityMapper.markEnded(id))!=1)
            throw new BusinessException(ErrorCode.SECKILL_NOT_PUBLISHABLE);
        if (published && remaining>0) {
            require(inventory.releaseActivity(activity.getProductId(),remaining));
            ledger(activity.getProductId(),"ACTIVITY_RELEASE",remaining,"SECKILL_ACTIVITY",id,null);
        }
        if (published) beforeCommit(() -> reservation.closeActivity(id), () -> reconcileRedis(id,null));
    }

    public SeckillActivity get(Long id) {
        var activity=activityMapper.selectById(id);
        if (activity==null) throw new BusinessException(ErrorCode.SECKILL_ACTIVITY_NOT_FOUND);
        return activity;
    }
    private SeckillActivity locked(Long id) {
        var activity=activityMapper.lockById(id);
        if (activity==null) throw new BusinessException(ErrorCode.SECKILL_ACTIVITY_NOT_FOUND);
        return activity;
    }
    public List<SeckillActivity> listPublished() {
        return activityMapper.selectList(new LambdaQueryWrapper<SeckillActivity>()
                .eq(SeckillActivity::getStatus,"PUBLISHED")
                .isNotNull(SeckillActivity::getPlatformBusinessId).orderByAsc(SeckillActivity::getStartAt));
    }
    public List<SeckillActivity> listForAdmin() {
        return activityMapper.selectList(new LambdaQueryWrapper<SeckillActivity>().orderByDesc(SeckillActivity::getCreatedAt));
    }
    public SeckillActivityView toView(SeckillActivity activity) {
        Product product=productMapper.selectById(activity.getProductId());
        return new SeckillActivityView(activity.getId(),activity.getProductId(),activity.getFarmerId(),
                activity.getStatus(),activity.getSeckillPrice(),activity.getTotalStock(),1,
                activity.getStartAt(),activity.getEndAt(),product==null?null:product.getName(),
                product==null?null:product.getImageUrl(),product==null?null:product.getPrice(),
                activity.getRemainingStock(),"PLATFORM",activity.getPlatformBusinessId());
    }

    @Transactional
    public OrderView rush(Long id, Long buyer, SeckillRequest request) {
        // ponytail: serialize one activity for consistency; measure throughput before relaxing this lock.
        var activity=locked(id);
        validateRunning(activity);
        if (seckillOrderMapper.selectCount(new LambdaQueryWrapper<SeckillOrder>()
                .eq(SeckillOrder::getActivityId,id).eq(SeckillOrder::getBuyerId,buyer))>0)
            throw new BusinessException(ErrorCode.SECKILL_ALREADY_BOUGHT);
        inventory.lockByProductId(activity.getProductId());
        // Repair a previous failed Redis response from authoritative database stock before retrying.
        reservation.restoreStock(id,activity.getRemainingStock());
        reservation.forgetFailedBuyer(id,buyer);
        onRollback(() -> reconcileRedis(id,buyer));
        reservation.reserve(id,buyer);
        try {
            Product product=productMapper.selectById(activity.getProductId());
            if (!platformProduct(product) || activityMapper.deductRemaining(id)!=1
                    || inventory.lockForOrder(activity.getProductId(),1)!=1)
                throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK);
            Order order=Order.createPlatformSeckill(nextOrderNo(),buyer,activity.getSeckillPrice(),
                    request.receiverName(),request.receiverPhone(),request.receiverAddress());
            order.setPlatformBusinessId(activity.getPlatformBusinessId());
            orderMapper.insert(order);
            OrderItem item=OrderItem.create(order.getId(),product.getId(),product.getName(),product.getImageUrl(),
                    product.getOriginPlace(),activity.getSeckillPrice(),1);
            orderItemMapper.insert(item);
            seckillOrderMapper.insert(SeckillOrder.create(id,order.getId(),buyer));
            ledger(product.getId(),"ORDER_LOCK",1,"ORDER",order.getId(),buyer);
            var view=new OrderItemView(item.getId(),item.getProductId(),item.getProductName(),item.getProductImageUrl(),
                    item.getOriginPlace(),item.getUnitPrice(),item.getQuantity(),item.getSubtotal());
            return new OrderView(order.getId(),order.getOrderNo(),buyer,null,order.getStatus(),order.getOrderType(),
                    order.getTotalAmount(),order.getReceiverName(),order.getReceiverPhone(),order.getReceiverAddress(),
                    List.of(view),order.getSellerType(),order.getPlatformBusinessId(),order.getCarrier(),order.getTrackingNo(),
                    order.getShippedAt(),order.getPaidAt(),order.getCompletedAt(),order.getRefundedAt());
        } catch (RuntimeException exception) {
            if (!TransactionSynchronizationManager.isSynchronizationActive()) reservation.compensate(id,buyer);
            throw new BusinessException(ErrorCode.SECKILL_ORDER_FAILED);
        }
    }

    public void reserve(Long id, Long buyer) { validateRunning(get(id)); reservation.reserve(id,buyer); }
    private void validateRunning(SeckillActivity activity) {
        var now=LocalDateTime.now();
        if (!"PUBLISHED".equals(activity.getStatus()) || now.isBefore(activity.getStartAt()))
            throw new BusinessException(ErrorCode.SECKILL_NOT_STARTED);
        if (!now.isBefore(activity.getEndAt())) throw new BusinessException(ErrorCode.SECKILL_ENDED);
    }

    @Transactional
    public void cancel(Long activityId, Long buyer) {
        var link=seckillOrderMapper.selectOne(new LambdaQueryWrapper<SeckillOrder>()
                .eq(SeckillOrder::getActivityId,activityId).eq(SeckillOrder::getBuyerId,buyer));
        if (link==null) throw new BusinessException(ErrorCode.ORDER_NOT_FOUND);
        cancelOrder(link.getOrderId(),buyer);
    }

    @Transactional
    public void cancelOrder(Long orderId, Long buyer) {
        var link=seckillOrderMapper.selectOne(new LambdaQueryWrapper<SeckillOrder>()
                .eq(SeckillOrder::getOrderId,orderId).eq(SeckillOrder::getBuyerId,buyer));
        if (link==null) throw new BusinessException(ErrorCode.ORDER_NOT_FOUND);
        var activity=locked(link.getActivityId());
        inventory.lockByProductId(activity.getProductId());
        require(orderMapper.markCancelledIfPending(orderId));
        int q=link.getQuantity();
        boolean running="PUBLISHED".equals(activity.getStatus()) && LocalDateTime.now().isBefore(activity.getEndAt());
        if (running) {
            require(inventory.restoreToActivity(activity.getProductId(),q));
            require(activityMapper.restoreRemaining(activity.getId(),q));
            beforeCommit(() -> reservation.releaseOrRestore(activity.getId(),activity.getRemainingStock()+q),
                    () -> reservation.undoCancellationRelease(activity.getId(),q));
        } else require(inventory.restoreToAvailable(activity.getProductId(),q));
        ledger(activity.getProductId(),running?"ORDER_CANCEL_ACTIVITY":"ORDER_CANCEL_AVAILABLE",q,"ORDER",orderId,buyer);
    }

    @Transactional
    public void cancelExpired() { for (var activity:activityMapper.selectExpired(LocalDateTime.now())) end(activity.getId()); }

    private boolean platformProduct(Product product) {
        return product!=null && "PLATFORM".equals(product.getOwnerType()) && "SECKILL_ONLY".equals(product.getSaleMode());
    }
    private void require(int updated) { if (updated!=1) throw new BusinessException(ErrorCode.INVALID_ORDER_STATUS); }
    private void ledger(Long product,String type,int q,String ref,Long id,Long actor) {
        require(inventory.recordLedger(product,type,q,ref,id,actor));
    }
    // Keep Redis updates inside the database lock window and undo them when commit fails.
    private void beforeCommit(Runnable change,Runnable rollback) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) { change.run(); return; }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            private boolean attempted;
            @Override public void beforeCommit(boolean readOnly) { attempted=true; change.run(); }
            @Override public void afterCompletion(int status) { if (attempted && status!=STATUS_COMMITTED) rollback.run(); }
        });
    }
    private void onRollback(Runnable rollback) {
        if (TransactionSynchronizationManager.isSynchronizationActive())
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) { if (status!=STATUS_COMMITTED) rollback.run(); }
            });
    }
    private void reconcileRedis(Long id,Long failedBuyer) {
        var transaction=new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transaction.executeWithoutResult(status -> {
            var activity=locked(id);
            if (failedBuyer!=null && seckillOrderMapper.selectCount(new LambdaQueryWrapper<SeckillOrder>()
                    .eq(SeckillOrder::getActivityId,id).eq(SeckillOrder::getBuyerId,failedBuyer))==0)
                reservation.forgetFailedBuyer(id,failedBuyer);
            if ("PUBLISHED".equals(activity.getStatus())) reservation.restoreStock(id,activity.getRemainingStock());
            else reservation.closeActivity(id);
        });
    }
    private String nextOrderNo() {
        return "SK"+DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS").format(LocalDateTime.now())
                +"%06d".formatted(ThreadLocalRandom.current().nextInt(1_000_000));
    }
}
