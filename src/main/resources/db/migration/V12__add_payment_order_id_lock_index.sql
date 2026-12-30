-- Ordered current reads lock all attempts for one Order by Payment root ID.
CREATE INDEX idx_payment_order_id ON payment (order_id, payment_id);
