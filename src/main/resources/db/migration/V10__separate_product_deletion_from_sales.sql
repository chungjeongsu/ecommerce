-- Preserve the old sales stop before removing the old Product/Variant states.
UPDATE inventory i
JOIN variant v ON v.variant_id = i.variant_id
JOIN product p ON p.product_id = v.product_id
SET i.inventory_status = CASE
    WHEN EXISTS (SELECT 1 FROM inventory_reservation r
        WHERE r.inventory_id = i.inventory_id AND r.inventory_reservation_status = 'RESERVED')
    THEN 'CLOSING' ELSE 'CLOSED' END
WHERE i.inventory_status = 'ACTIVE'
  AND (p.product_status = 'STOPPED' OR v.variant_status = 'STOPPED');

-- STOPPED does not establish deletion intent. IDs and all references remain intact.
UPDATE product SET product_status = 'ACTIVE' WHERE product_status IN ('ON_SALE', 'STOPPED');
UPDATE variant SET variant_status = 'ACTIVE' WHERE variant_status = 'STOPPED';
ALTER TABLE product ADD CONSTRAINT chk_product_status CHECK (product_status IN ('ACTIVE', 'DELETED'));
ALTER TABLE variant ADD CONSTRAINT chk_variant_status CHECK (variant_status IN ('ACTIVE', 'DELETED'));
