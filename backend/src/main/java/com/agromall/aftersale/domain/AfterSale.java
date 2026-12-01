package com.agromall.aftersale.domain;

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
@TableName("after_sales")
public class AfterSale {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String afterSaleNo;
    private Long orderId;
    private Long buyerId;
    private String type;
    private String reason;
    private String evidenceUrl;
    private String status;
    private String reviewNote;
    private Long reviewerId;
    private String returnCarrier;
    private String returnTrackingNo;
    private LocalDateTime refundedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static AfterSale create(String afterSaleNo, Long orderId, Long buyerId, String type,
                                   String reason, String evidenceUrl) {
        AfterSale afterSale = new AfterSale();
        afterSale.afterSaleNo = afterSaleNo;
        afterSale.orderId = orderId;
        afterSale.buyerId = buyerId;
        afterSale.type = type;
        afterSale.reason = reason;
        afterSale.evidenceUrl = evidenceUrl;
        afterSale.status = "PENDING_REVIEW";
        return afterSale;
    }
}
