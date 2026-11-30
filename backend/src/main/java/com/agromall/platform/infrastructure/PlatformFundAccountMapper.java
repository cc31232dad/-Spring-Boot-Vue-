package com.agromall.platform.infrastructure;
import com.agromall.platform.domain.PlatformFundAccount;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
@Mapper public interface PlatformFundAccountMapper extends BaseMapper<PlatformFundAccount> {
    @org.apache.ibatis.annotations.Select("SELECT * FROM platform_fund_account WHERE id=#{id} FOR UPDATE")
    PlatformFundAccount selectByIdForUpdate(@Param("id") long id);
    @Update("UPDATE platform_fund_account SET balance=balance+#{amount}, version=version+1 WHERE id=#{id}") int topUp(@Param("id") long id, @Param("amount") java.math.BigDecimal amount);
    @Update("UPDATE platform_fund_account SET frozen_amount=frozen_amount+#{amount}, version=version+1 WHERE id=#{id} AND balance-frozen_amount>=#{amount}") int freeze(@Param("id") long id, @Param("amount") java.math.BigDecimal amount);
    @Update("UPDATE platform_fund_account SET frozen_amount=frozen_amount-#{amount}, version=version+1 WHERE id=#{id} AND frozen_amount>=#{amount}") int release(@Param("id") long id, @Param("amount") java.math.BigDecimal amount);
    @Update("UPDATE platform_fund_account SET balance=balance-#{amount}, frozen_amount=frozen_amount-#{amount}, version=version+1 WHERE id=#{id} AND balance>=#{amount} AND frozen_amount>=#{amount}") int settle(@Param("id") long id, @Param("amount") java.math.BigDecimal amount);
}
