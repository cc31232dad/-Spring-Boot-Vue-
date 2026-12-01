package com.agromall.admin.application;

import com.agromall.admin.api.AdminStatisticsView;
import com.agromall.admin.domain.DailySales;
import com.agromall.admin.infrastructure.AdminStatisticsMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Service
public class AdminStatisticsService {
    private final AdminStatisticsMapper statisticsMapper;

    public AdminStatisticsService(AdminStatisticsMapper statisticsMapper) {
        this.statisticsMapper = statisticsMapper;
    }

    public AdminStatisticsView load() {
        Map<String, DailySales> salesByDay = statisticsMapper.dailySales().stream()
                .collect(Collectors.toMap(DailySales::getDay, Function.identity()));
        List<DailySales> trend = IntStream.range(0, 14)
                .mapToObj(offset -> {
                    String day = LocalDate.now().minusDays(offset).toString();
                    return salesByDay.getOrDefault(day, emptyDay(day));
                })
                .toList();
        return new AdminStatisticsView(statisticsMapper.totalSalesAmount(), statisticsMapper.totalSalesQuantity(),
                statisticsMapper.paidOrderCount(), trend, statisticsMapper.farmerRanking());
    }

    private DailySales emptyDay(String day) {
        DailySales empty = new DailySales();
        empty.setDay(day);
        empty.setSalesQuantity(0L);
        empty.setSalesAmount(BigDecimal.ZERO);
        return empty;
    }
}
