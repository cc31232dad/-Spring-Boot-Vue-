-- Older releases could allocate one product pool to multiple future activities.
-- Preserve history and orders; end ambiguous activities and release the shared pool once.
CREATE TEMPORARY TABLE legacy_multi_activity_products AS
SELECT product_id FROM seckill_activity WHERE status='PUBLISHED' AND platform_business_id IS NOT NULL
GROUP BY product_id HAVING COUNT(*)>1;

INSERT INTO platform_stock_ledger
(platform_product_id,type,quantity,available_after,activity_reserved_after,order_locked_after,reference_type)
SELECT i.platform_product_id,'MIGRATION_ACTIVITY_RELEASE',i.activity_reserved_stock,
       i.available_stock+i.activity_reserved_stock,0,i.order_locked_stock,'MIGRATION'
FROM platform_inventory i JOIN legacy_multi_activity_products p ON p.product_id=i.platform_product_id
WHERE i.activity_reserved_stock>0;

UPDATE platform_inventory i JOIN legacy_multi_activity_products p ON p.product_id=i.platform_product_id
SET i.available_stock=i.available_stock+i.activity_reserved_stock,i.activity_reserved_stock=0,i.version=i.version+1;

UPDATE seckill_activity a JOIN legacy_multi_activity_products p ON p.product_id=a.product_id
SET a.status='ENDED',a.remaining_stock=0 WHERE a.status='PUBLISHED';

DROP TEMPORARY TABLE legacy_multi_activity_products;
