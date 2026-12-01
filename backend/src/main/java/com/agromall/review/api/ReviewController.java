package com.agromall.review.api;

import com.agromall.auth.security.JwtService;
import com.agromall.common.api.ApiResponse;
import com.agromall.review.application.ReviewService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class ReviewController {
    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @GetMapping("/api/products/{productId}/reviews")
    public ApiResponse<List<ReviewView>> productReviews(@PathVariable Long productId) {
        return ApiResponse.ok(reviewService.listProductReviews(productId));
    }

    @GetMapping("/api/orders/{orderId}/reviews")
    public ApiResponse<List<ReviewView>> orderReviews(@AuthenticationPrincipal JwtService.JwtPrincipal principal,
                                                       @PathVariable Long orderId) {
        return ApiResponse.ok(reviewService.listOrderReviews(principal.userId(), orderId));
    }

    @PostMapping("/api/orders/{orderId}/reviews")
    public ApiResponse<ReviewView> create(@AuthenticationPrincipal JwtService.JwtPrincipal principal,
                                          @PathVariable Long orderId,
                                          @Valid @RequestBody CreateReviewRequest request) {
        return ApiResponse.ok(reviewService.create(principal.userId(), orderId, request));
    }
}
