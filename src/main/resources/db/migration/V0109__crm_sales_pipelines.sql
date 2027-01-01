CREATE TABLE crm_pipelines (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id uuid NOT NULL REFERENCES organizations(uuid),
    name text NOT NULL CHECK (btrim(name) <> ''),
    is_default boolean NOT NULL DEFAULT false,
    is_active boolean NOT NULL DEFAULT true,
    UNIQUE (organization_id, id),
    CHECK (NOT is_default OR is_active)
);

CREATE UNIQUE INDEX crm_pipelines_org_name_idx ON crm_pipelines (organization_id, lower(name));
CREATE UNIQUE INDEX crm_pipelines_org_default_idx ON crm_pipelines (organization_id) WHERE is_default;

INSERT INTO crm_pipelines (organization_id, name, is_default)
SELECT uuid, 'Default', true FROM organizations;

ALTER TABLE crm_pipeline_stages ADD COLUMN pipeline_id uuid;

UPDATE crm_pipeline_stages AS stage
SET pipeline_id = pipeline.id
FROM crm_pipelines AS pipeline
WHERE pipeline.organization_id = stage.organization_id AND pipeline.is_default;

ALTER TABLE crm_pipeline_stages
    ALTER COLUMN pipeline_id SET NOT NULL,
    DROP CONSTRAINT crm_pipeline_unique_code_per_org,
    ADD CONSTRAINT crm_pipeline_stage_code_per_pipeline UNIQUE (pipeline_id, code),
    ADD CONSTRAINT crm_pipeline_stage_org_fk FOREIGN KEY (organization_id, pipeline_id)
        REFERENCES crm_pipelines (organization_id, id);

CREATE INDEX crm_pipeline_stage_order_idx ON crm_pipeline_stages (pipeline_id, sort_order);
