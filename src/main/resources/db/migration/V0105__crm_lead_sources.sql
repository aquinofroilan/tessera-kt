CREATE TABLE crm_lead_sources (
    id              uuid PRIMARY KEY,
    organization_id uuid NOT NULL REFERENCES organizations(uuid),
    name            varchar(120) NOT NULL CHECK (btrim(name) <> ''),
    is_active       boolean NOT NULL DEFAULT true,
    UNIQUE (organization_id, id)
);

CREATE UNIQUE INDEX crm_lead_sources_org_name_idx
    ON crm_lead_sources (organization_id, lower(name));

ALTER TABLE crm_leads
    DROP COLUMN source,
    ADD COLUMN source_id uuid,
    ADD CONSTRAINT crm_leads_source_fk FOREIGN KEY (organization_id, source_id)
        REFERENCES crm_lead_sources (organization_id, id);

CREATE INDEX crm_leads_org_source_idx ON crm_leads (organization_id, source_id);
