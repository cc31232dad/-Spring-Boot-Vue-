package com.agromall.order.application;

import com.agromall.cart.application.CartService;
import com.agromall.cart.domain.CartItem;
import com.agromall.common.exception.BusinessException;
import com.agromall.common.exception.ErrorCode;
import com.agromall.order.api.CheckoutRequest;
import com.agromall.order.api.OrderItemView;
import com.agromall.order.api.OrderView;
import com.agromall.order.api.ShipOrderRequest;
import com.agromall.order.domain.Order;
import com.agromall.order.domain.OrderItem;
import com.agromall.order.domain.OrderStatus;
import com.agromall.order.infrastructure.OrderItemMapper;
import com.agromall.order.infrastructure.OrderMapper;
import com.agromall.product.domain.Product;
import com.agromall.product.domain.ProductStatus;
import com.agromall.product.infrastructure.ProductMapper;
import com.agromall.platform.infrastructure.PlatformInventoryMapper;
import com.agromall.seckill.application.SeckillService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class OrderService {

    private static final DateTimeFormatter ORDER_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private final CartService cartService;
    private final ProductMapper productMapper;
    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final PlatformInventoryMapper platformInventoryMapper;
    private final SeckillService seckillService;

    public OrderService(CartService cartService, ProductMapper productMapper, OrderMapper orderMapper,
                        OrderItemMapper orderItemMapper, PlatformInventoryMapper platformInventoryMapper, SeckillService seckillService) {
        this.cartService = cartService;
        this.productMapper = productMapper;
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.platformInventoryMapper = platformInventoryMapper;
        this.seckillService = seckillService;
    }

    @Transactional
    public List<OrderView> checkout(Long buyerId, CheckoutRequest request) {
        List<CartItem> cartItems = cartService.getOwnedItemsForCheckout(buyerId, request.cartItemIds());
        if (cartItems.size() != request.cartItemIds().size()) {
            throw new BusinessException(ErrorCode.CART_ITEM_NOT_FOUND);
        }
        Map<Long, Product> products = productsById(cartItems);
        for (CartItem item : cartItems) {
            Product product = products.get(item.getProductId());
            if (!ProductStatus.ON_SALE.name().equals(product.getStatus()) || "PLATFORM".equals(product.getOwnerType())
                    || "SECKILL_ONLY".equals(product.getSaleMode()) || product.getFarmerId() == null) {
                throw new BusinessException(ErrorCode.PRODUCT_UNAVAILABLE);
            }
            if (item.getQuantity() > product.getStock()) {
                throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK);
            }
        }

        Map<Long, List<CartItem>> itemsByFarmer = cartItems.stream()
                .collect(Collectors.groupingBy(item -> products.get(item.getProductId()).getFarmerId(),
                        LinkedHashMap::new, Collectors.toList()));
        List<OrderView> orders = itemsByFarmer.values().stream()
                .map(items -> createOrder(buyerId, request, items, products))
                .toList();
        cartService.deleteItems(buyerId, request.cartItemIds());
        return orders;
    }

    public List<OrderView> getMyOrders(Long buyerId) {
        return getMyOrders(buyerId, null, 0, Integer.MAX_VALUE);
    }

    public List<OrderView> getMyOrders(Long buyerId, String status, int page, int size) {
        String normalizedStatus = normalizeStatus(status);
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        LambdaQueryWrapper<Order> query = new LambdaQueryWrapper<Order>().eq(Order::getBuyerId, buyerId)
                .orderByDesc(Order::getCreatedAt);
        if (normalizedStatus != null) query.eq(Order::getStatus, normalizedStatus);
        if (size != Integer.MAX_VALUE) query.last("LIMIT " + safeSize + " OFFSET " + (long) safePage * safeSize);
        return orderMapper.selectList(query)
                .stream().map(this::toView).toList();
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank() || "all".equalsIgnoreCase(status)) return null;
        return switch (status.toLowerCase()) {
            case "wait", "pending_payment" -> OrderStatus.PENDING_PAYMENT.name();
            case "ship", "shipped" -> OrderStatus.SHIPPED.name();
            case "pending_shipment" -> OrderStatus.PENDING_SHIPMENT.name();
            case "done", "completed" -> OrderStatus.COMPLETED.name();
            case "cancelled", "canceled" -> OrderStatus.CANCELLED.name();
            default -> status.toUpperCase();
        };
    }

    public OrderView getMyOrder(Long buyerId, Long orderId) {
        return toView(ownedOrder(buyerId, orderId));
    }

    public List<OrderView> listFarmerOrders(Long farmerId) {
        return orderMapper.selectList(new LambdaQueryWrapper<Order>()
                        .eq(Order::getFarmerId, farmerId)
                        .orderByDesc(Order::getCreatedAt))
                .stream().map(this::toView).toList();
    }

    @Transactional
    public OrderView shipOrder(Long farmerId, Long orderId, ShipOrderRequest request) {
        Order order = farmerOrder(farmerId, orderId);
        if (orderMapper.markShippedIfPending(orderId, request.carrier().trim(), request.trackingNo().trim()) != 1) {
            throw new BusinessException(ErrorCode.INVALID_ORDER_STATUS);
        }
        order.setStatus(OrderStatus.SHIPPED.name());
        order.setCarrier(request.carrier().trim());
        order.setTrackingNo(request.trackingNo().trim());
        order.setShippedAt(LocalDateTime.now());
        return toView(order);
    }

    public List<OrderView> listAdminOrders() {
        return orderMapper.selectList(new LambdaQueryWrapper<Order>()
                        .orderByDesc(Order::getCreatedAt))
                .stream().map(this::toView).toList();
    }

    public List<OrderView> listPlatformOrders() {
        return orderMapper.selectList(new LambdaQueryWrapper<Order>()
                        .eq(Order::getSellerType, "PLATFORM")
                        .orderByDesc(Order::getCreatedAt))
                .stream().map(this::toView).toList();
    }

    @Transactional
    public OrderView shipPlatformOrder(Long orderId) {
        return shipPlatformOrder(orderId, new ShipOrderRequest("平台物流", "PL" + orderId + System.currentTimeMillis()));
    }

    @Transactional
    public OrderView shipPlatformOrder(Long orderId, ShipOrderRequest request) {
        Order order = orderMapper.selectById(orderId);
        if (order == null || !"PLATFORM".equals(order.getSellerType())) {
            throw new BusinessException(ErrorCode.INVALID_ORDER_STATUS);
        }
        List<OrderItem> items=orderItems(orderId);
        for (OrderItem item : items) platformInventoryMapper.lockByProductId(item.getProductId());
        if (orderMapper.markShippedIfPending(orderId, request.carrier().trim(), request.trackingNo().trim())!=1) throw new BusinessException(ErrorCode.INVALID_ORDER_STATUS);
        for (OrderItem item : items) {
            if (platformInventoryMapper.ship(item.getProductId(), item.getQuantity()) != 1) {
                throw new BusinessException(ErrorCode.INVALID_ORDER_STATUS);
            }
            if (platformInventoryMapper.recordLedger(item.getProductId(), "ORDER_SHIP", item.getQuantity(), "ORDER", orderId, null) != 1) {
                throw new BusinessException(ErrorCode.INVALID_ORDER_STATUS);
            }
        }
        order.setStatus(OrderStatus.SHIPPED.name());
        order.setCarrier(request.carrier().trim());
        order.setTrackingNo(request.trackingNo().trim());
        order.setShippedAt(LocalDateTime.now());
        return toView(order);
    }

    @Transactional
    public OrderView cancel(Long buyerId, Long orderId) {
        Order order = ownedOrder(buyerId, orderId);
        if ("PLATFORM".equals(order.getSellerType())) {
            seckillService.cancelOrder(orderId, buyerId);
            order.setStatus(OrderStatus.CANCELLED.name());
            return toView(order);
        }
        if (orderMapper.markCancelledIfAwaitingPayment(orderId) != 1) {
            throw new BusinessException(ErrorCode.INVALID_ORDER_STATUS);
        }
        restoreNormalOrderStock(orderId);
        order.setStatus(OrderStatus.CANCELLED.name());
        return toView(order);
    }

    @Transactional
    public void cancelExpiredPaymentOrder(Long orderId) {
        Order order = orderMapper.selectById(orderId);
        if (order == null || "PLATFORM".equals(order.getSellerType())
                || !OrderStatus.PENDING_PAYMENT.name().equals(order.getStatus())) {
            return;
        }
        if (orderMapper.markCancelledIfAwaitingPayment(orderId) == 1) {
            restoreNormalOrderStock(orderId);
        }
    }

    private void restoreNormalOrderStock(Long orderId) {
        for (OrderItem item : orderItems(orderId)) {
            if (productMapper.restoreStock(item.getProductId(), item.getQuantity()) != 1) {
                throw new BusinessException(ErrorCode.INTERNAL_ERROR);
            }
        }
    }

    @Transactional
    public OrderView complete(Long buyerId, Long orderId) {
        Order order = ownedOrder(buyerId, orderId);
        if (orderMapper.markCompletedIfShipped(orderId) != 1) {
            throw new BusinessException(ErrorCode.INVALID_ORDER_STATUS);
        }
        order.setStatus(OrderStatus.COMPLETED.name());
        order.setCompletedAt(LocalDateTime.now());
        return toView(order);
    }

    private OrderView createOrder(Long buyerId, CheckoutRequest request, List<CartItem> cartItems,
                                  Map<Long, Product> products) {
        Long farmerId = products.get(cartItems.getFirst().getProductId()).getFarmerId();
        BigDecimal total = cartItems.stream()
                .map(item -> products.get(item.getProductId()).getPrice()
                        .multiply(BigDecimal.valueOf(item.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        Order order = Order.create(nextOrderNo(), buyerId, farmerId, total, request.receiverName(),
                request.receiverPhone(), request.receiverAddress());
        orderMapper.insert(order);

        List<OrderItem> items = cartItems.stream().map(cartItem -> {
            Product product = products.get(cartItem.getProductId());
            OrderItem item = OrderItem.create(order.getId(), product.getId(), product.getName(), product.getImageUrl(),
                    product.getOriginPlace(), product.getPrice(), cartItem.getQuantity());
            orderItemMapper.insert(item);
            if (productMapper.deductStock(product.getId(), cartItem.getQuantity()) != 1) {
                throw deductionFailure(product.getId());
            }
            return item;
        }).toList();
        return toView(order, items);
    }

    private BusinessException deductionFailure(Long productId) {
        Product product = productMapper.selectById(productId);
        if (product == null) {
            return new BusinessException(ErrorCode.PRODUCT_NOT_FOUND);
        }
        if (!ProductStatus.ON_SALE.name().equals(product.getStatus())) {
            return new BusinessException(ErrorCode.PRODUCT_UNAVAILABLE);
        }
        return new BusinessException(ErrorCode.INSUFFICIENT_STOCK);
    }

    private Map<Long, Product> productsById(List<CartItem> cartItems) {
        Map<Long, Product> products = productMapper.selectBatchIds(cartItems.stream()
                        .map(CartItem::getProductId).distinct().toList())
                .stream().collect(Collectors.toMap(Product::getId, Function.identity()));
        if (products.size() != cartItems.stream().map(CartItem::getProductId).distinct().count()) {
            throw new BusinessException(ErrorCode.PRODUCT_NOT_FOUND);
        }
        return products;
    }

    private Order ownedOrder(Long buyerId, Long orderId) {
        Order order = orderMapper.selectOne(new LambdaQueryWrapper<Order>()
                .eq(Order::getId, orderId).eq(Order::getBuyerId, buyerId));
        if (order == null) {
            throw new BusinessException(ErrorCode.ORDER_NOT_FOUND);
        }
        return order;
    }

    private Order farmerOrder(Long farmerId, Long orderId) {
        Order order = orderMapper.selectOne(new LambdaQueryWrapper<Order>()
                .eq(Order::getId, orderId).eq(Order::getFarmerId, farmerId));
        if (order == null) {
            throw new BusinessException(ErrorCode.ORDER_NOT_FOUND);
        }
        return order;
    }

    private List<OrderItem> orderItems(Long orderId) {
        return orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .eq(OrderItem::getOrderId, orderId).orderByAsc(OrderItem::getId));
    }

    private OrderView toView(Order order) {
        return toView(order, orderItems(order.getId()));
    }

    private OrderView toView(Order order, List<OrderItem> items) {
        List<OrderItemView> views = items.stream().map(item -> new OrderItemView(item.getId(), item.getProductId(),
                item.getProductName(), item.getProductImageUrl(), item.getOriginPlace(), item.getUnitPrice(),
                item.getQuantity(), item.getSubtotal())).toList();
        return new OrderView(order.getId(), order.getOrderNo(), order.getBuyerId(), order.getFarmerId(),
                order.getStatus(), order.getOrderType(), order.getTotalAmount(), order.getReceiverName(), order.getReceiverPhone(),
                order.getReceiverAddress(), views, order.getSellerType(), order.getPlatformBusinessId(), order.getCarrier(),
                order.getTrackingNo(), order.getShippedAt(), order.getPaidAt(), order.getCompletedAt(), order.getRefundedAt());
    }

    private String nextOrderNo() {
        return "ORD" + ORDER_TIME_FORMAT.format(LocalDateTime.now())
                + "%06d".formatted(ThreadLocalRandom.current().nextInt(1_000_000));
    }
}
