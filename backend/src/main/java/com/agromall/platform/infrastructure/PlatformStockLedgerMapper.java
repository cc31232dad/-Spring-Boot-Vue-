package com.agromall.platform.infrastructure;

import com.agromall.platform.domain.PlatformStockLedger;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.util.List;

@Mapper
public interface PlatformStockLedgerMapper extends BaseMapper<PlatformStockLedger> {
    @Select("SELECT * FROM platform_stock_ledger WHERE reference_type='PROCUREMENT' AND reference_id=#{id} ORDER BY id")
    List<PlatformStockLedger> selectForProcurement(@Param("id") long procurementId);
}
