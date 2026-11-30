ALTER TABLE platform_procurement ADD COLUMN return_reason VARCHAR(255) NULL;
CREATE UNIQUE INDEX uk_fund_ledger_reference_type
    ON platform_fund_ledger (reference_type, reference_id, type);
