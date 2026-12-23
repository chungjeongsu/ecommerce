ALTER TABLE inventory_reservation
    ADD CONSTRAINT uk_inventory_reservation_order UNIQUE (inventory_id, order_id);

ALTER TABLE inventory_reservation
    DROP INDEX uk_inventory_reservation_order_item;
