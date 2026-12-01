package com.agromall.admin.api;

import com.agromall.admin.domain.DailySales;
import com.agromall.admin.domain.FarmerSales;

import java.math.BigDecimal;
import java.util.List;

public record AdminStatisticsView(BigDecimal salesAmount, Long salesQuantity, Long paidOrderCount,
                                  List<DailySales> dailySales, List<FarmerSales> farmerRanking) {
}
