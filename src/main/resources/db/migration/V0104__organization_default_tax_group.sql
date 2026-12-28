ALTER TABLE organizations
    ADD COLUMN default_tax_group_id uuid REFERENCES tax_groups(id) ON DELETE RESTRICT;
