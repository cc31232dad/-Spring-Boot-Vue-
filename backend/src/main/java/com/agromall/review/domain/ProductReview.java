package com.agromall.review.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@TableName("product_reviews")
public class ProductReview {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long orderId;
    private Long orderItemId;
    private Long productId;
    private Long buyerId;
    private Integer rating;
    private String content;
    private LocalDateTime createdAt;

    public static ProductReview create(Long orderId, Long orderItemId, Long productId, Long buyerId,
                                       Integer rating, String content) {
        ProductReview review = new ProductReview();
        review.orderId = orderId;
        review.orderItemId = orderItemId;
        review.productId = productId;
        review.buyerId = buyerId;
        review.rating = rating;
        review.content = content;
        return review;
    }
}
