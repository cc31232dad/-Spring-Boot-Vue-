package com.agromall.review.infrastructure;

import com.agromall.review.domain.ProductReview;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface ProductReviewMapper extends BaseMapper<ProductReview> {
    default ProductReview findByOrderItem(Long orderItemId) {
        return selectOne(Wrappers.<ProductReview>lambdaQuery().eq(ProductReview::getOrderItemId, orderItemId));
    }

    default List<ProductReview> findByProduct(Long productId) {
        return selectList(Wrappers.<ProductReview>lambdaQuery()
                .eq(ProductReview::getProductId, productId).orderByDesc(ProductReview::getCreatedAt));
    }

    default List<ProductReview> findByOrder(Long orderId) {
        return selectList(Wrappers.<ProductReview>lambdaQuery().eq(ProductReview::getOrderId, orderId));
    }
}
