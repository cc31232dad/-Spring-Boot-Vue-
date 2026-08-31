package com.agromall.platform.domain;
import com.baomidou.mybatisplus.annotation.*; import lombok.Data; import java.math.BigDecimal;
@Data @TableName("platform_fund_account") public class PlatformFundAccount { @TableId(type=IdType.AUTO) private Long id; private Long platformBusinessId; private BigDecimal balance; private BigDecimal frozenAmount; private Long version; }
