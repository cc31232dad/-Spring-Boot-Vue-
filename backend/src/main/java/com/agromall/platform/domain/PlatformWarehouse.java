package com.agromall.platform.domain;
import com.baomidou.mybatisplus.annotation.TableId; import com.baomidou.mybatisplus.annotation.TableName; import lombok.Data; import java.time.LocalDateTime;
@Data @TableName("platform_warehouse") public class PlatformWarehouse { @TableId private Long id; private Long platformBusinessId; private String name; private LocalDateTime createdAt; }
