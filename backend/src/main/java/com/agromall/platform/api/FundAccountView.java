package com.agromall.platform.api;
import com.agromall.platform.domain.PlatformFundAccount; import java.math.BigDecimal;
public record FundAccountView(BigDecimal balance, BigDecimal frozenAmount) { public static FundAccountView from(PlatformFundAccount a){ return new FundAccountView(a.getBalance(),a.getFrozenAmount()); } }
