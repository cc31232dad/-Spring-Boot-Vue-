ALTER TABLE seckill_activity ADD COLUMN remaining_stock INT NOT NULL DEFAULT 0;
UPDATE seckill_activity a LEFT JOIN platform_inventory i ON i.platform_product_id=a.product_id
SET a.remaining_stock=COALESCE(i.activity_reserved_stock,0)
WHERE a.status='PUBLISHED' AND a.platform_business_id IS NOT NULL;
UPDATE seckill_activity SET limit_per_user=1;
ALTER TABLE seckill_activity ADD CONSTRAINT chk_seckill_remaining CHECK (remaining_stock>=0);
ALTER TABLE seckill_activity ADD CONSTRAINT chk_seckill_one_per_user CHECK (limit_per_user=1);
