-- Writes by old application versions must be stopped before this migration.
-- Validate before any persistent DDL/DML (MySQL DDL implicitly commits).
-- On failure inspect the offending PAID order IDs; do not manufacture payments
-- or reservations. After a partial DDL failure inspect CHECK and order values
-- before repairing Flyway through the normal deployment procedure.
DROP PROCEDURE IF EXISTS validate_paid_orders_v11;
DELIMITER $$
CREATE PROCEDURE validate_paid_orders_v11()
BEGIN
    IF EXISTS (
        SELECT 1 FROM orders o WHERE o.order_status = 'PAID' AND (
            (SELECT COUNT(*) FROM payment p WHERE p.order_id=o.order_id AND p.payment_status='DONE') <> 1
            OR NOT EXISTS (SELECT 1 FROM payment p WHERE p.order_id=o.order_id AND p.payment_status='DONE'
                AND p.amount=(SELECT SUM(i.unit_price*i.quantity) FROM order_item i WHERE i.order_id=o.order_id))
            OR NOT EXISTS (SELECT 1 FROM order_item i WHERE i.order_id=o.order_id)
            OR EXISTS (SELECT 1 FROM order_item i WHERE i.order_id=o.order_id AND
                (SELECT COUNT(*) FROM inventory_reservation r JOIN inventory v ON v.inventory_id=r.inventory_id
                 WHERE r.order_id=o.order_id AND r.order_item_id=i.order_item_id AND v.variant_id=i.variant_id
                 AND r.quantity=i.quantity AND r.inventory_reservation_status='CONFIRMED') <> 1)
            OR (SELECT COUNT(*) FROM inventory_reservation r WHERE r.order_id=o.order_id)
                <> (SELECT COUNT(*) FROM order_item i WHERE i.order_id=o.order_id)
        )
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'V11: inconsistent PAID orders; inspect DONE payment and exact CONFIRMED reservations';
    END IF;
END$$
DELIMITER ;
CALL validate_paid_orders_v11();
DROP PROCEDURE validate_paid_orders_v11;
ALTER TABLE orders DROP CHECK chk_orders_status;
UPDATE orders SET order_status='ACCEPTED' WHERE order_status IN ('READY','PAID');
ALTER TABLE orders ADD CONSTRAINT chk_orders_status CHECK (order_status IN ('ACCEPTED','CANCELLED','EXPIRED'));
