package com.agromall.platform.domain;
import com.baomidou.mybatisplus.annotation.*; import lombok.Data; import java.math.BigDecimal; import java.time.LocalDateTime;
@Data @TableName("platform_fund_ledger") public class PlatformFundLedger { @TableId(type=IdType.AUTO) private Long id; private Long platformFundAccountId; private String type; private BigDecimal amount; private BigDecimal balanceAfter; private BigDecimal frozenAfter; private Long referenceId; private Long operatorId; private String referenceType; private String source; private String reason; private LocalDateTime createdAt; }
