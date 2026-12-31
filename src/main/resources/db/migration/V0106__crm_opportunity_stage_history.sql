CREATE TABLE crm_opportunity_stage_history (
    id                uuid PRIMARY KEY,
    organization_id   uuid NOT NULL REFERENCES organizations(uuid),
    opportunity_id    uuid NOT NULL REFERENCES crm_opportunities(id) ON DELETE CASCADE,
    from_stage_id     uuid,
    from_stage_name   text,
    to_stage_id       uuid NOT NULL,
    to_stage_name     text NOT NULL,
    changed_at        timestamptz NOT NULL,
    changed_by        uuid NOT NULL,
    CONSTRAINT crm_opp_stage_history_from_chk
        CHECK ((from_stage_id IS NULL) = (from_stage_name IS NULL)),
    CONSTRAINT crm_opp_stage_history_change_chk
        CHECK (from_stage_id IS DISTINCT FROM to_stage_id)
);

CREATE INDEX crm_opp_stage_history_lookup_idx
    ON crm_opportunity_stage_history (organization_id, opportunity_id, changed_at DESC, id DESC);
