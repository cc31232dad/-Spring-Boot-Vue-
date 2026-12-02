package com.agromall.platform.application;

import com.agromall.common.exception.BusinessException;
import com.agromall.common.exception.ErrorCode;
import com.agromall.platform.api.*;
import com.agromall.platform.domain.*;
import com.agromall.platform.infrastructure.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.List;

@Service
public class PlatformFundService {
    private static final long ACCOUNT_ID = 1;
    private final PlatformFundAccountMapper accounts;
    private final PlatformFundLedgerMapper ledgers;

    public PlatformFundService(PlatformFundAccountMapper accounts, PlatformFundLedgerMapper ledgers) {
        this.accounts = accounts;
        this.ledgers = ledgers;
    }

    public FundAccountView account() { return FundAccountView.from(accounts.selectById(ACCOUNT_ID)); }
    public List<FundLedgerView> ledger() { return ledgers.selectAllNewest().stream().map(FundLedgerView::from).toList(); }

    public List<FundLedgerView> ledgerForProcurement(long procurementId) {
        return ledgers.selectForProcurement(procurementId).stream().map(FundLedgerView::from).toList();
    }

    @Transactional
    public FundAccountView topUp(long operatorId, FundTopUpRequest request) {
        validateAmount(request.amount());
        if (request.source() == null || request.source().isBlank() || request.source().length() > 100
                || request.reason() == null || request.reason().isBlank() || request.reason().length() > 255) {
            throw new BusinessException(ErrorCode.PLATFORM_FUND_OPERATION_INVALID);
        }
        mutate(accounts.topUp(ACCOUNT_ID, request.amount()), ErrorCode.PLATFORM_FUND_OPERATION_INVALID);
        PlatformFundAccount account = accounts.selectByIdForUpdate(ACCOUNT_ID);
        PlatformFundLedger ledger = ledger("TOP_UP", request.amount(), account, null, operatorId);
        ledger.setSource(request.source().trim());
        ledger.setReason(request.reason().trim());
        ledgers.insert(ledger);
        return FundAccountView.from(account);
    }

    @Transactional public void freeze(BigDecimal amount) { freeze(amount, null, null); }
    @Transactional public void release(BigDecimal amount) { release(amount, null, null); }
    @Transactional public void settle(BigDecimal amount) { settle(amount, null, null); }

    @Transactional
    public void freeze(BigDecimal amount, Long referenceId, Long operatorId) {
        validateAmount(amount);
        mutate(accounts.freeze(ACCOUNT_ID, amount), ErrorCode.PLATFORM_FUNDS_INSUFFICIENT);
        writeLedger("FREEZE", amount, referenceId, operatorId);
    }

    @Transactional
    public void release(BigDecimal amount, Long referenceId, Long operatorId) {
        validateAmount(amount);
        mutate(accounts.release(ACCOUNT_ID, amount), ErrorCode.PLATFORM_FUND_OPERATION_INVALID);
        writeLedger("RELEASE", amount, referenceId, operatorId);
    }

    @Transactional
    public void settle(BigDecimal amount, Long referenceId, Long operatorId) {
        validateAmount(amount);
        mutate(accounts.settle(ACCOUNT_ID, amount), ErrorCode.PLATFORM_FUND_OPERATION_INVALID);
        writeLedger("SETTLE", amount, referenceId, operatorId);
    }

    private void writeLedger(String type, BigDecimal amount, Long referenceId, Long operatorId) {
        // A locking read returns the current balance even if the caller established an earlier snapshot.
        PlatformFundAccount account = accounts.selectByIdForUpdate(ACCOUNT_ID);
        ledgers.insert(ledger(type, amount, account, referenceId, operatorId));
    }

    private PlatformFundLedger ledger(String type, BigDecimal amount, PlatformFundAccount account,
                                      Long referenceId, Long operatorId) {
        PlatformFundLedger ledger = new PlatformFundLedger();
        ledger.setPlatformFundAccountId(ACCOUNT_ID);
        ledger.setType(type);
        ledger.setAmount(amount);
        ledger.setBalanceAfter(account.getBalance());
        ledger.setFrozenAfter(account.getFrozenAmount());
        ledger.setReferenceType(referenceId == null ? null : "PROCUREMENT");
        ledger.setReferenceId(referenceId);
        ledger.setOperatorId(operatorId);
        return ledger;
    }

    private void validateAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || amount.scale() > 2 || amount.precision() - amount.scale() > 12) {
            throw new BusinessException(ErrorCode.PLATFORM_FUND_OPERATION_INVALID);
        }
    }

    private void mutate(int rows, ErrorCode code) { if (rows != 1) throw new BusinessException(code); }
}
