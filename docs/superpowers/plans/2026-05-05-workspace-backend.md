# Workspace Backend Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Connect the existing settings, search, knowledge, automation, prompt, conversation, and status shell controls to real backend APIs.

**Architecture:** Keep the current Spring Boot layered style. Add small API controllers and services around persisted settings, prompt templates, automations, conversation summaries, and workspace status while extending the existing knowledge and chat services.

**Tech Stack:** Java 21, Spring Boot 3.5, JDBC, Liquibase, JUnit 5, React/Vite frontend.

---

### Task 1: Backend Contract Tests

**Files:**
- Create: `src/test/java/com/zp/aicodinglangchain4j/api/WorkspaceApiTest.java`

- [ ] Add MockMvc tests for `/api/chat/stream`, `/api/workspace/status`, `/api/settings`, `/api/prompts`, `/api/automations`, `/api/conversations`, and knowledge detail/search/delete.
- [ ] Run `mvn test -Dtest=WorkspaceApiTest` and verify the tests fail because endpoints or methods are missing.

### Task 2: Persistence Schema

**Files:**
- Modify: `src/main/resources/db/changelog/changelog_workspace_init.xml`
- Modify: `src/main/resources/db/changelog/db.changelog-master.xml`

- [ ] Add `workspace_setting`, `prompt_template`, and `automation_task` tables.
- [ ] Include the new changelog in the master changelog.

### Task 3: Backend Services And Controllers

**Files:**
- Create: `src/main/java/com/zp/aicodinglangchain4j/workspace/WorkspaceSettings.java`
- Create: `src/main/java/com/zp/aicodinglangchain4j/workspace/WorkspaceStatus.java`
- Create: `src/main/java/com/zp/aicodinglangchain4j/workspace/WorkspaceSettingsService.java`
- Create: `src/main/java/com/zp/aicodinglangchain4j/workspace/PromptTemplate.java`
- Create: `src/main/java/com/zp/aicodinglangchain4j/workspace/PromptTemplateService.java`
- Create: `src/main/java/com/zp/aicodinglangchain4j/workspace/AutomationTask.java`
- Create: `src/main/java/com/zp/aicodinglangchain4j/workspace/AutomationService.java`
- Create: `src/main/java/com/zp/aicodinglangchain4j/workspace/ConversationSummary.java`
- Create: `src/main/java/com/zp/aicodinglangchain4j/workspace/ConversationService.java`
- Create: `src/main/java/com/zp/aicodinglangchain4j/api/WorkspaceController.java`
- Create: `src/main/java/com/zp/aicodinglangchain4j/api/SettingsController.java`
- Create: `src/main/java/com/zp/aicodinglangchain4j/api/PromptController.java`
- Create: `src/main/java/com/zp/aicodinglangchain4j/api/AutomationController.java`
- Create: `src/main/java/com/zp/aicodinglangchain4j/api/ConversationController.java`
- Modify: `src/main/java/com/zp/aicodinglangchain4j/api/ChatController.java`
- Modify: `src/main/java/com/zp/aicodinglangchain4j/api/KnowledgeController.java`
- Modify: `src/main/java/com/zp/aicodinglangchain4j/rag/KnowledgeBaseService.java`
- Modify: `src/main/java/com/zp/aicodinglangchain4j/chat/ChatRequest.java`
- Modify: `src/main/java/com/zp/aicodinglangchain4j/chat/RagChatService.java`

- [ ] Implement missing endpoints and service methods to satisfy the contract tests.
- [ ] Keep external AI calls out of tests by using local mode and service mocks.

### Task 4: Frontend Wiring

**Files:**
- Modify: `frontend/src/main.tsx`
- Modify: `frontend/src/styles.css`

- [ ] Add API types for settings, status, prompts, automations, and conversations.
- [ ] Replace placeholder navigation behavior with real views and requests.
- [ ] Connect settings form, automation list/actions, knowledge detail/delete/search, prompt template selection, and status refresh.

### Task 5: Verification

**Commands:**
- `mvn test`
- `cd frontend; .\node\npm.cmd run build`

- [ ] If Java 21 is not available, report the exact Java blocker and still run frontend build.
- [ ] Fix compile or type errors surfaced by available verification.
