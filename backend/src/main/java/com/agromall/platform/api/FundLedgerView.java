package com.agromall.platform.api;
import com.agromall.platform.domain.PlatformFundLedger;
import java.math.BigDecimal;
import java.time.LocalDateTime;
public record FundLedgerView(Long id, String type, BigDecimal amount, BigDecimal balanceAfter,
                             BigDecimal frozenAfter, String referenceType, Long referenceId,
                             Long operatorId, String source, String reason, LocalDateTime createdAt) {
    public static FundLedgerView from(PlatformFundLedger l) {
        return new FundLedgerView(l.getId(),l.getType(),l.getAmount(),l.getBalanceAfter(),l.getFrozenAfter(),
                l.getReferenceType(),l.getReferenceId(),l.getOperatorId(),l.getSource(),l.getReason(),l.getCreatedAt());
    }
}
