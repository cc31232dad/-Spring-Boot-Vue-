package com.agromall.review.application;

import com.agromall.common.exception.BusinessException;
import com.agromall.common.exception.ErrorCode;
import com.agromall.order.domain.Order;
import com.agromall.order.domain.OrderItem;
import com.agromall.order.domain.OrderStatus;
import com.agromall.order.infrastructure.OrderItemMapper;
import com.agromall.order.infrastructure.OrderMapper;
import com.agromall.review.api.CreateReviewRequest;
import com.agromall.review.api.ReviewView;
import com.agromall.review.domain.ProductReview;
import com.agromall.review.infrastructure.ProductReviewMapper;
import com.agromall.user.domain.User;
import com.agromall.user.infrastructure.UserMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ReviewService {
    private final ProductReviewMapper reviewMapper;
    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final UserMapper userMapper;

    public ReviewService(ProductReviewMapper reviewMapper, OrderMapper orderMapper,
                         OrderItemMapper orderItemMapper, UserMapper userMapper) {
        this.reviewMapper = reviewMapper;
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.userMapper = userMapper;
    }

    @Transactional
    public ReviewView create(Long buyerId, Long orderId, CreateReviewRequest request) {
        Order order = orderMapper.selectById(orderId);
        if (order == null) throw new BusinessException(ErrorCode.ORDER_NOT_FOUND);
        if (!order.getBuyerId().equals(buyerId)) throw new BusinessException(ErrorCode.FORBIDDEN);
        if (!OrderStatus.COMPLETED.name().equals(order.getStatus())) {
            throw new BusinessException(ErrorCode.REVIEW_INVALID);
        }
        OrderItem item = orderItemMapper.selectById(request.orderItemId());
        if (item == null || !item.getOrderId().equals(orderId) || reviewMapper.findByOrderItem(item.getId()) != null) {
            throw new BusinessException(ErrorCode.REVIEW_INVALID);
        }
        ProductReview review = ProductReview.create(orderId, item.getId(), item.getProductId(), buyerId,
                request.rating(), request.content().trim());
        try {
            reviewMapper.insert(review);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ErrorCode.REVIEW_INVALID);
        }
        return toView(review);
    }

    public List<ReviewView> listProductReviews(Long productId) {
        return reviewMapper.findByProduct(productId).stream().map(this::toView).toList();
    }

    public List<ReviewView> listOrderReviews(Long buyerId, Long orderId) {
        Order order = orderMapper.selectById(orderId);
        if (order == null) throw new BusinessException(ErrorCode.ORDER_NOT_FOUND);
        if (!order.getBuyerId().equals(buyerId)) throw new BusinessException(ErrorCode.FORBIDDEN);
        return reviewMapper.findByOrder(orderId).stream().map(this::toView).toList();
    }

    private ReviewView toView(ProductReview review) {
        User user = userMapper.selectById(review.getBuyerId());
        String username = user == null ? "用户" : user.getUsername();
        String masked = username.length() < 2 ? username + "**" : username.substring(0, 1) + "**";
        return new ReviewView(review.getId(), review.getOrderId(), review.getOrderItemId(), review.getProductId(),
                review.getRating(), review.getContent(), masked, review.getCreatedAt());
    }
}
