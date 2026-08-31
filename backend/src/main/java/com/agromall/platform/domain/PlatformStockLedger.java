package com.agromall.platform.domain;
import com.baomidou.mybatisplus.annotation.*; import lombok.Data; import java.time.LocalDateTime;
@Data @TableName("platform_stock_ledger") public class PlatformStockLedger { @TableId(type=IdType.AUTO) private Long id; private Long platformProductId,referenceId,operatorId; private String type,referenceType; private Integer quantity,availableAfter,activityReservedAfter,orderLockedAfter; private LocalDateTime createdAt; }
