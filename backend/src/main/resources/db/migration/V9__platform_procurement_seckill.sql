CREATE TABLE platform_business (
    id BIGINT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE platform_warehouse (
    id BIGINT PRIMARY KEY,
    platform_business_id BIGINT NOT NULL,
    name VARCHAR(100) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE platform_fund_account (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    platform_business_id BIGINT NOT NULL UNIQUE,
    balance DECIMAL(14,2) NOT NULL DEFAULT 0,
    frozen_amount DECIMAL(14,2) NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT chk_platform_fund_balance CHECK (balance >= 0),
    CONSTRAINT chk_platform_fund_frozen CHECK (frozen_amount >= 0)
);

CREATE TABLE platform_fund_ledger (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    platform_fund_account_id BIGINT NOT NULL,
    type VARCHAR(32) NOT NULL,
    amount DECIMAL(14,2) NOT NULL,
    balance_after DECIMAL(14,2) NOT NULL,
    frozen_after DECIMAL(14,2) NOT NULL,
    reference_type VARCHAR(32), reference_id BIGINT, operator_id BIGINT,
    source VARCHAR(100), reason VARCHAR(255), created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE platform_procurement (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    procurement_no VARCHAR(40) NOT NULL UNIQUE,
    farmer_id BIGINT NOT NULL, source_product_id BIGINT NOT NULL,
    platform_product_id BIGINT NULL, quantity INT NOT NULL, unit_price DECIMAL(10,2) NOT NULL,
    total_amount DECIMAL(14,2) NOT NULL, delivery_deadline DATETIME NOT NULL,
    status VARCHAR(32) NOT NULL, note VARCHAR(500), carrier_name VARCHAR(100), tracking_no VARCHAR(100),
    created_by BIGINT NOT NULL, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT chk_procurement_quantity CHECK (quantity > 0), CONSTRAINT chk_procurement_price CHECK (unit_price >= 0), CONSTRAINT chk_procurement_total CHECK (total_amount >= 0)
);

CREATE TABLE platform_inventory (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, platform_product_id BIGINT NOT NULL UNIQUE,
    available_stock INT NOT NULL DEFAULT 0, activity_reserved_stock INT NOT NULL DEFAULT 0, order_locked_stock INT NOT NULL DEFAULT 0, version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT chk_platform_inventory_available CHECK (available_stock >= 0), CONSTRAINT chk_platform_inventory_activity CHECK (activity_reserved_stock >= 0), CONSTRAINT chk_platform_inventory_order CHECK (order_locked_stock >= 0)
);

CREATE TABLE platform_stock_ledger (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, platform_product_id BIGINT NOT NULL, type VARCHAR(32) NOT NULL, quantity INT NOT NULL, available_after INT NOT NULL, activity_reserved_after INT NOT NULL, order_locked_after INT NOT NULL, reference_type VARCHAR(32), reference_id BIGINT, operator_id BIGINT, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_platform_ledger_quantity CHECK (quantity > 0)
);

INSERT INTO platform_business (id, name) VALUES (1, '平台自营') ON DUPLICATE KEY UPDATE name=VALUES(name);
INSERT INTO platform_warehouse (id, platform_business_id, name) VALUES (1, 1, '中心仓') ON DUPLICATE KEY UPDATE name=VALUES(name);
INSERT INTO platform_fund_account (platform_business_id) VALUES (1) ON DUPLICATE KEY UPDATE platform_business_id=VALUES(platform_business_id);

ALTER TABLE product MODIFY farmer_id BIGINT NULL,
    ADD COLUMN owner_type VARCHAR(16) NOT NULL DEFAULT 'FARMER',
    ADD COLUMN sale_mode VARCHAR(20) NOT NULL DEFAULT 'NORMAL',
    ADD COLUMN platform_business_id BIGINT NULL,
    ADD COLUMN source_product_id BIGINT NULL;
ALTER TABLE orders MODIFY farmer_id BIGINT NULL,
    ADD COLUMN seller_type VARCHAR(16) NOT NULL DEFAULT 'FARMER',
    ADD COLUMN platform_business_id BIGINT NULL;
UPDATE seckill_activity SET status='ENDED' WHERE farmer_id IS NOT NULL AND status IN ('DRAFT','PUBLISHED');
ALTER TABLE seckill_activity MODIFY farmer_id BIGINT NULL,
    ADD COLUMN platform_business_id BIGINT NULL;
