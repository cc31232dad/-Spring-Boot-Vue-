package com.agromall.admin.domain;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class FarmerSales {
    private Long farmerId;
    private String farmerName;
    private Long salesQuantity;
    private BigDecimal salesAmount;
}
