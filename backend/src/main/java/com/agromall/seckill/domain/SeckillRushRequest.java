package com.agromall.seckill.domain;

import com.agromall.seckill.api.SeckillRequest;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@TableName("seckill_rush_requests")
public class SeckillRushRequest {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String requestId;
    private Long activityId;
    private Long buyerId;
    private String receiverName;
    private String receiverPhone;
    private String receiverAddress;
    private String status;
    private Long orderId;
    private String failureReason;
    private Integer publishAttempts;
    private LocalDateTime nextRetryAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableField(exist = false)
    private String orderNoForView;

    public static SeckillRushRequest pending(String requestId, Long activityId, Long buyerId, SeckillRequest receiver) {
        var result = new SeckillRushRequest();
        result.requestId = requestId;
        result.activityId = activityId;
        result.buyerId = buyerId;
        result.receiverName = receiver.receiverName();
        result.receiverPhone = receiver.receiverPhone();
        result.receiverAddress = receiver.receiverAddress();
        result.status = "PENDING";
        result.publishAttempts = 0;
        result.nextRetryAt = LocalDateTime.now();
        return result;
    }

    public boolean active() {
        return "PENDING".equals(status) || "QUEUED".equals(status);
    }
}
