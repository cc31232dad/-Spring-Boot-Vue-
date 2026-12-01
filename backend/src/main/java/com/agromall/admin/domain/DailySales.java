package com.agromall.admin.domain;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class DailySales {
    private String day;
    private Long salesQuantity;
    private BigDecimal salesAmount;
}
