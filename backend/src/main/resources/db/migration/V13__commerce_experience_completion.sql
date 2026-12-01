ALTER TABLE orders
    ADD COLUMN paid_at DATETIME NULL AFTER total_amount,
    ADD COLUMN carrier VARCHAR(50) NULL AFTER receiver_address,
    ADD COLUMN tracking_no VARCHAR(80) NULL AFTER carrier,
    ADD COLUMN shipped_at DATETIME NULL AFTER tracking_no,
    ADD COLUMN completed_at DATETIME NULL AFTER shipped_at,
    ADD COLUMN refunded_at DATETIME NULL AFTER completed_at;

ALTER TABLE payment_records DROP CHECK chk_payment_records_status;
ALTER TABLE payment_records
    ADD CONSTRAINT chk_payment_records_status CHECK (status IN ('PENDING', 'PAID', 'FAILED', 'CLOSED', 'REFUNDED'));

CREATE TABLE product_reviews (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    order_item_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    buyer_id BIGINT NOT NULL,
    rating TINYINT NOT NULL,
    content VARCHAR(1000) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_product_reviews_order_item UNIQUE (order_item_id),
    CONSTRAINT chk_product_reviews_rating CHECK (rating BETWEEN 1 AND 5),
    INDEX idx_product_reviews_product (product_id),
    INDEX idx_product_reviews_order (order_id),
    INDEX idx_product_reviews_buyer (buyer_id)
);

CREATE TABLE after_sales (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    after_sale_no VARCHAR(40) NOT NULL,
    order_id BIGINT NOT NULL,
    buyer_id BIGINT NOT NULL,
    type VARCHAR(24) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    evidence_url VARCHAR(500) NULL,
    status VARCHAR(24) NOT NULL,
    review_note VARCHAR(500) NULL,
    reviewer_id BIGINT NULL,
    return_carrier VARCHAR(50) NULL,
    return_tracking_no VARCHAR(80) NULL,
    refunded_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_after_sales_no UNIQUE (after_sale_no),
    CONSTRAINT uk_after_sales_order UNIQUE (order_id),
    CONSTRAINT chk_after_sales_type CHECK (type IN ('REFUND', 'RETURN_REFUND')),
    CONSTRAINT chk_after_sales_status CHECK (status IN ('PENDING_REVIEW', 'WAITING_RETURN', 'RETURNED', 'REJECTED', 'REFUNDED', 'CANCELLED')),
    INDEX idx_after_sales_buyer (buyer_id),
    INDEX idx_after_sales_status (status)
);

CREATE TABLE password_reset_tokens (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    token_hash CHAR(64) NOT NULL,
    expires_at DATETIME NOT NULL,
    used_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_password_reset_tokens_hash UNIQUE (token_hash),
    INDEX idx_password_reset_tokens_user (user_id),
    INDEX idx_password_reset_tokens_expiry (expires_at)
);

INSERT INTO roles (code)
SELECT 'SUPER_ADMIN' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE code = 'SUPER_ADMIN');

CREATE TABLE admin_audit_logs (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    actor_id BIGINT NULL,
    http_method VARCHAR(10) NOT NULL,
    resource_path VARCHAR(255) NOT NULL,
    response_status INT NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_admin_audit_actor (actor_id),
    INDEX idx_admin_audit_created (created_at)
);
