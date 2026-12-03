ALTER TABLE product
    ADD CONSTRAINT uk_product_seller_name UNIQUE (seller_id, name);
