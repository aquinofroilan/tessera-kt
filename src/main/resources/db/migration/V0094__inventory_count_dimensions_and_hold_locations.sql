ALTER TABLE inventory_count_lines
    ADD COLUMN location_id uuid REFERENCES warehouse_locations(id),
    ADD COLUMN lot_number varchar(128),
    ADD COLUMN expected_serial_numbers jsonb NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN counted_serial_numbers jsonb,
    ADD COLUMN adjustment_movement_ids jsonb NOT NULL DEFAULT '[]'::jsonb;

ALTER TABLE inventory_holds
    ADD COLUMN location_id uuid REFERENCES warehouse_locations(id);
