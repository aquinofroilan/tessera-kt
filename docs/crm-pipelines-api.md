# CRM sales pipelines

`V0109` creates a Default pipeline in each existing organization and assigns its current stages to that pipeline. The migration preserves stage IDs, stage order and behavior, opportunity assignments and outcomes, and stage history. New workspaces receive a Default pipeline when they first use pipeline settings.

All routes below are under `/api/v1/crm`. Reads require `crm:read`. Writes require `crm:write`. Requests use the active organization.

| Operation | Request |
| --- | --- |
| List pipelines | `GET /pipelines?activeOnly=false` includes deactivated pipelines. The default filter shows active pipelines. |
| Create a named pipeline | `POST /pipelines` with `{"name":"Renewals"}`. Names are unique within the workspace, ignoring case. |
| Read a pipeline | `GET /pipelines/{id}` |
| Rename, deactivate, or reactivate | `PUT /pipelines/{id}` with optional `name` and `isActive` fields. The Default pipeline must stay active. |
| Manage stages in a pipeline | Use the existing `/pipeline-stages` routes with `?pipelineId={id}`. Stage codes and order are scoped to the selected pipeline. |
| Filter opportunities | `GET /opportunities?pipelineId={id}`. Responses include `pipelineId` and `pipelineName`. |

Omitting `pipelineId` on stage routes, opportunity lists, creation, or lead conversion selects the Default pipeline. For creation or conversion into another pipeline, supply its ID alongside the initial non-terminal stage.

An ordinary stage update or close operation must target an active stage in the opportunity's current active pipeline. To transfer an open opportunity, use `POST /opportunities/{id}/move-pipeline` with `pipelineId` and `stageId` for an active, non-terminal destination stage. A successful transfer records the previous and destination stages in history. Existing opportunities in a deactivated pipeline remain readable and open deals can still transfer out.
