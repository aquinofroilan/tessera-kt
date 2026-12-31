ALTER TABLE crm_opportunity_stage_history
    ADD CONSTRAINT crm_opp_stage_history_from_fk FOREIGN KEY (from_stage_id) REFERENCES crm_pipeline_stages(id),
    ADD CONSTRAINT crm_opp_stage_history_to_fk FOREIGN KEY (to_stage_id) REFERENCES crm_pipeline_stages(id),
    ADD CONSTRAINT crm_opp_stage_history_actor_fk FOREIGN KEY (changed_by) REFERENCES users(uuid);
