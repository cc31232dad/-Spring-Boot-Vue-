package com.agromall.platform.domain;
import com.baomidou.mybatisplus.annotation.TableId; import com.baomidou.mybatisplus.annotation.TableName; import lombok.Data; import java.time.LocalDateTime;
@Data @TableName("platform_business") public class PlatformBusiness { @TableId private Long id; private String name; private LocalDateTime createdAt; }
