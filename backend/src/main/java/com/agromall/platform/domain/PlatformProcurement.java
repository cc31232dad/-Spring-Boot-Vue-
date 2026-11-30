package com.agromall.platform.domain;
import com.baomidou.mybatisplus.annotation.*; import lombok.Data; import java.math.BigDecimal; import java.time.LocalDateTime;
@Data @TableName("platform_procurement") public class PlatformProcurement { @TableId(type=IdType.AUTO) private Long id; private String procurementNo; private Long farmerId, sourceProductId, platformProductId; private Integer quantity; private BigDecimal unitPrice,totalAmount; private LocalDateTime deliveryDeadline,createdAt,updatedAt; private String status,note,carrierName,trackingNo,returnReason; private Long createdBy;
 @TableField(exist=false) private String farmerName;
 @TableField(exist=false) private String productName;
 @TableField(exist=false) private String productImageUrl;
}
