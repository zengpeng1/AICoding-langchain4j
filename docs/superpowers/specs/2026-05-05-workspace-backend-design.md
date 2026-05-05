# Workspace Backend Design

## Goal

Turn the existing shell controls into real workspace capabilities backed by Spring Boot APIs and persisted state where it matters.

## Scope

This iteration connects the current UI surface instead of introducing a new product model. Settings, search, knowledge management, prompt templates, automation entries, conversation history, and runtime status get real API contracts. Automations are manageable records for now; executing scheduled jobs is outside this iteration.

## Backend Design

The backend keeps the existing chat and knowledge services, then adds small focused services for workspace settings, prompt templates, automations, conversation summaries, and status aggregation.

Knowledge gets detail, search, and delete operations. Chat streaming is exposed at `/api/chat/stream` to match the frontend. Workspace settings are persisted in MySQL through a simple key/value table so model, RAG mode, retrieval limit, temperature, and streaming preference survive refreshes. Prompt templates are returned by API and can be sent with a chat request. Automation records can be listed, created, toggled, and deleted.

## Frontend Design

The current three-column layout stays intact. Left navigation switches real views inside the same workspace: chat, search, knowledge, automation, and settings. The right console reads backend status/settings rather than relying only on local state. Prompt template clicks update the active template and the next chat request includes that template id.

## Error Handling

Controllers return HTTP 400 for invalid user input and HTTP 404 for missing documents, settings targets, or automation records. Frontend requests surface the backend message in the existing notice bar.

## Testing

Controller tests cover the new API contracts without calling external AI services. Service tests cover knowledge search/delete and settings defaults/persistence using in-memory dependencies where possible.
