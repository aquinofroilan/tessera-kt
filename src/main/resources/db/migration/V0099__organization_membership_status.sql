ALTER TABLE user_role_assignments
    ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT TRUE;
