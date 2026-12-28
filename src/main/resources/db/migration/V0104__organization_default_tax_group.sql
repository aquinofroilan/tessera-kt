ALTER TABLE organizations
    ADD COLUMN default_tax_group_id uuid REFERENCES tax_groups(id) ON DELETE RESTRICT,
    ADD CONSTRAINT organizations_default_tax_group_unique UNIQUE (default_tax_group_id);
