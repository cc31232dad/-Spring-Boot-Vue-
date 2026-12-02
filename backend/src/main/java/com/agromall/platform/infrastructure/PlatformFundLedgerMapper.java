package com.agromall.platform.infrastructure;
import com.agromall.platform.domain.PlatformFundLedger; import com.baomidou.mybatisplus.core.mapper.BaseMapper; import org.apache.ibatis.annotations.Mapper;
@Mapper public interface PlatformFundLedgerMapper extends BaseMapper<PlatformFundLedger> {
 @org.apache.ibatis.annotations.Select("SELECT * FROM platform_fund_ledger ORDER BY id DESC")
 java.util.List<PlatformFundLedger> selectAllNewest();
 @org.apache.ibatis.annotations.Select("SELECT * FROM platform_fund_ledger WHERE reference_type='PROCUREMENT' AND reference_id=#{id} ORDER BY id")
 java.util.List<PlatformFundLedger> selectForProcurement(@org.apache.ibatis.annotations.Param("id") long procurementId);
}
