package com.agromall.platform.application;
import com.agromall.common.exception.*; import com.agromall.platform.api.*; import com.agromall.platform.domain.*; import com.agromall.platform.infrastructure.*; import org.springframework.stereotype.Service; import org.springframework.transaction.annotation.Transactional; import java.math.BigDecimal;
@Service public class PlatformFundService {
 private static final long ACCOUNT_ID=1;
 private final PlatformFundAccountMapper accounts; private final PlatformFundLedgerMapper ledgers;
 public PlatformFundService(PlatformFundAccountMapper accounts, PlatformFundLedgerMapper ledgers){this.accounts=accounts;this.ledgers=ledgers;}
 public FundAccountView account(){ return FundAccountView.from(accounts.selectById(ACCOUNT_ID)); }
 @Transactional public FundAccountView topUp(long operatorId, FundTopUpRequest request){ if(request.amount()==null||request.amount().signum()<=0) throw new BusinessException(ErrorCode.PLATFORM_FUND_OPERATION_INVALID); if(accounts.topUp(ACCOUNT_ID,request.amount())!=1) throw new BusinessException(ErrorCode.PLATFORM_FUND_OPERATION_INVALID); PlatformFundAccount a=accounts.selectById(ACCOUNT_ID); PlatformFundLedger l=new PlatformFundLedger(); l.setPlatformFundAccountId(ACCOUNT_ID); l.setType("TOP_UP"); l.setAmount(request.amount()); l.setBalanceAfter(a.getBalance()); l.setFrozenAfter(a.getFrozenAmount()); l.setOperatorId(operatorId); l.setSource(request.source()); l.setReason(request.reason()); ledgers.insert(l); return FundAccountView.from(a); }
 @Transactional public void freeze(BigDecimal amount){ mutate(accounts.freeze(ACCOUNT_ID,amount),ErrorCode.PLATFORM_FUNDS_INSUFFICIENT); }
 @Transactional public void release(BigDecimal amount){ mutate(accounts.release(ACCOUNT_ID,amount),ErrorCode.PLATFORM_FUND_OPERATION_INVALID); }
 @Transactional public void settle(BigDecimal amount){ mutate(accounts.settle(ACCOUNT_ID,amount),ErrorCode.PLATFORM_FUND_OPERATION_INVALID); }
 private void mutate(int rows,ErrorCode code){ if(rows!=1) throw new BusinessException(code); }
}
