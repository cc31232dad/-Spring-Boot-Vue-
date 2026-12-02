CREATE TABLE platform_procurement_event (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    procurement_id BIGINT NOT NULL,
    action VARCHAR(24) NOT NULL,
    from_status VARCHAR(32),
    to_status VARCHAR(32) NOT NULL,
    operator_id BIGINT NOT NULL,
    note VARCHAR(255),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_proc_event_order FOREIGN KEY (procurement_id) REFERENCES platform_procurement(id),
    INDEX ix_proc_event_order (procurement_id, id)
);

INSERT INTO platform_procurement_event
    (procurement_id, action, to_status, operator_id, created_at)
SELECT id, 'CREATED', 'PENDING_FARMER', created_by, created_at
FROM platform_procurement;

CREATE INDEX ix_stock_ledger_reference ON platform_stock_ledger (reference_type, reference_id, id);
