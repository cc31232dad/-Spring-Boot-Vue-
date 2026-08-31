package com.agromall.platform.domain;
import com.baomidou.mybatisplus.annotation.*; import lombok.Data;
@Data @TableName("platform_inventory") public class PlatformInventory { @TableId(type=IdType.AUTO) private Long id; private Long platformProductId,version; private Integer availableStock,activityReservedStock,orderLockedStock; }
