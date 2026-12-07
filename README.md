# TeamOS

TeamOS is a multi-tenant team, workspace, and project management backend REST API built with **Java 21** and **Spring Boot 4.1.2**. It provides stateless JWT authentication, workspace-scoped role-based access control (RBAC), and project lifecycle management backed by MySQL and Spring Data JPA.

---

## Tech Stack

| Layer | Technology |
| --- | --- |
| Language & Runtime | Java 21 |
| Framework | Spring Boot 4.1.2 (Web MVC, Data JPA, Validation, Jackson) |
| Security | Spring Security + OAuth2 Resource Server (HS256 JWT via Nimbus) |
| Password Hashing | BCrypt (`BCryptPasswordEncoder`) |
| Database | MySQL (`mysql-connector-j`) |
| Build Tool | Maven (`mvnw` / `mvnw.cmd`) |
| Boilerplate Reduction | Lombok |
| Testing | JUnit 5, Mockito, Spring Boot `@WebMvcTest` / MockMvc |

---

## Project Structure

```text
src/main/java/com/tos/TeamOS/
├── TeamOsApplication.java
├── auth/
│   ├── controller/AuthController.java
│   ├── dto/                (ApiError, AuthResponse, LoginRequest, SignupRequest)
│   ├── exception/          (ApiExceptionHandler, custom auth exceptions)
│   ├── model/AppUser.java
│   ├── repository/UserRepository.java
│   ├── security/           (JwtConfiguration, SecurityConfiguration, SecurityApiExceptionHandler)
│   └── service/            (AuthService, JwtService)
├── workspace/
│   ├── controller/WorkspaceController.java
│   ├── dto/                (CreateWorkspaceRequest, UpdateWorkspaceRequest, WorkspaceResponse, ...)
│   ├── model/              (Workspace, WorkspaceMember, enums/WorkspaceRole)
│   ├── repository/         (WorkspaceRepository, WorkspaceMemberRepository)
│   └── service/            (WorkspaceService, WorkspaceServiceImpl)
├── project/
│   ├── controller/ProjectController.java
│   ├── dto/                (CreateProjectRequest, UpdateProjectRequest, ProjectResponse)
│   ├── model/              (Project, ProjectStatus)
│   ├── repository/         (ProjectRepository)
│   └── service/            (ProjectService, ProjectServiceImpl)
├── task/
│   ├── controller/TaskController.java
│   ├── dto/                (CreateTaskRequest, UpdateTaskRequest, AssignTaskRequest, TaskResponse, ...)
│   ├── model/              (Task, TaskComment, TaskStatus, TaskPriority)
│   ├── repository/         (TaskRepository, TaskCommentRepository)
│   └── service/            (TaskService, TaskServiceImpl)
├── collaboration/
│   ├── controller/         (ActivityController, NotificationController, ChatController, ChatWebSocketController)
│   ├── dto/                (ActivityEventResponse, NotificationResponse, ChatMessageResponse, ...)
│   ├── event/              (TeamActivityEvent, TeamNotificationEvent, CollaborationEventListener)
│   ├── model/              (ActivityEvent, Notification, ChatMessage, ActivityType, NotificationType, ChatMessageType)
│   ├── repository/         (ActivityEventRepository, NotificationRepository, ChatMessageRepository)
│   ├── service/            (ActivityService*, NotificationService*, ChatService*)
│   └── websocket/          (WebSocketConfiguration, WebSocketAuthChannelInterceptor)
├── meeting/
│   ├── controller/MeetingController.java
│   ├── dto/                (CreateMeetingRequest, UpdateMeetingRequest, MeetingResponse, ...)
│   ├── model/              (Meeting, MeetingAttendee, MeetingActionItem, MeetingStatus, AttendeeStatus)
│   ├── repository/         (MeetingRepository, MeetingAttendeeRepository, MeetingActionItemRepository)
│   └── service/            (MeetingService, MeetingServiceImpl)
├── document/
│   ├── controller/DocumentController.java
│   ├── dto/                (CreateDocumentRequest, UpdateDocumentRequest, DocumentResponse, DocumentVersionResponse)
│   ├── model/              (Document, DocumentVersion)
│   ├── repository/         (DocumentRepository, DocumentVersionRepository)
│   └── service/            (DocumentService, DocumentServiceImpl)
├── ai/
│   ├── controller/AiAssistantController.java
│   ├── dto/                (ProjectInsightsResponse, AiAnswerResponse, MeetingSummaryResponse, TaskSuggestionResponse, TaskBreakdownResponse, ...)
│   └── service/            (AiClient, GeminiAiClient, TeamPilotAiService, TeamPilotAiServiceImpl)
└── search/
    ├── controller/SemanticSearchController.java
    ├── dto/                (SemanticSearchRequest, SemanticSearchResult, RagQuestionRequest, RagAnswerResponse, ReindexResponse)
    ├── event/              (KnowledgeIndexEvent, KnowledgeSyncEventListener)
    ├── model/              (KnowledgeVector, KnowledgeSourceType)
    ├── repository/         (KnowledgeVectorRepository)
    └── service/            (EmbeddingService, HybridEmbeddingService, SemanticSearchService, SemanticSearchServiceImpl)
```

---

## Data Model

```mermaid
erDiagram
    APP_USERS ||--o{ WORKSPACES : "owns (owner_id)"
    APP_USERS ||--o{ WORKSPACE_MEMBERS : "has membership"
    WORKSPACES ||--o{ WORKSPACE_MEMBERS : "contains"
    WORKSPACES ||--o{ PROJECTS : "contains"
    APP_USERS ||--o{ PROJECTS : "creates (created_by)"
    PROJECTS ||--o{ TASKS : "contains"
    APP_USERS ||--o{ TASKS : "creates / assigned"
    TASKS ||--o{ TASKS : "parent_task_id (subtasks)"
    TASKS ||--o{ TASK_COMMENTS : "has comments"
    APP_USERS ||--o{ TASK_COMMENTS : "authors"

    APP_USERS {
        Long id PK
        String name "max 100, not null"
        String email "unique, max 254, not null"
        String passwordHash "BCrypt, not null"
    }

    WORKSPACES {
        Long id PK
        String name "max 100, not null"
        String description "max 500"
        Long owner_id FK
        LocalDateTime createdAt
        LocalDateTime updatedAt
    }

    WORKSPACE_MEMBERS {
        Long id PK
        Long workspace_id FK "unique(workspace_id, user_id)"
        Long user_id FK
        WorkspaceRole role "OWNER | ADMIN | MEMBER | VIEWER"
        LocalDateTime joinedAt
    }

    PROJECTS {
        Long id PK
        String name "max 150, not null"
        String description "max 1000"
        Long workspace_id FK
        Long created_by FK
        ProjectStatus status "PLANNING | ACTIVE | ON_HOLD | COMPLETED | ARCHIVED"
        LocalDate startDate
        LocalDate dueDate
        LocalDateTime createdAt
        LocalDateTime updatedAt
    }

    TASKS {
        Long id PK
        String title "max 200, not null"
        String description "max 2000"
        Long project_id FK
        Long created_by FK
        Long assignee_id FK
        Long parent_task_id FK
        TaskStatus status "TODO | IN_PROGRESS | IN_REVIEW | DONE"
        TaskPriority priority "LOW | MEDIUM | HIGH | URGENT"
        LocalDate dueDate
        LocalDateTime createdAt
        LocalDateTime updatedAt
    }

    TASK_COMMENTS {
        Long id PK
        Long task_id FK
        Long author_id FK
        String content "max 2000, not null"
        LocalDateTime createdAt
        LocalDateTime updatedAt
    }
```

---

## Getting Started

### Prerequisites

* **JDK 21**
* **MySQL** running locally (default database: `teamosdb`)

### Configuration

Copy the sample configuration file before running locally (`application.properties` is gitignored so local credentials and API keys are never pushed to GitHub):

```powershell
Copy-Item src/main/resources/application.properties.example src/main/resources/application.properties
```

Then update `src/main/resources/application.properties` (or set environment variables):

| Property | Environment Variable | Default | Notes |
| --- | --- | --- | --- |
| `spring.datasource.url` | — | `jdbc:mysql://localhost:3306/teamosdb` | Create the `teamosdb` schema before running |
| `spring.datasource.username` | `DB_USERNAME` | `root` | Override for non-local environments |
| `spring.datasource.password` | `DB_PASSWORD` | `your_mysql_password` | Set your local MySQL password |
| `spring.jpa.hibernate.ddl-auto` | — | `update` | Auto-updates schema on startup |
| `jwt.secret` | `JWT_SECRET` | Example placeholder | Must be at least **32 UTF-8 bytes** |
| `jwt.issuer` | — | `https://teamos.local` | Validated on incoming JWTs |
| `jwt.expiration` | — | `PT1H` | ISO-8601 duration (default 1 hour) |
| `cors.allowed-origins` | `CORS_ALLOWED_ORIGINS` | `http://localhost:3000,http://localhost:5173` | Comma-separated origin allowlist |
| `ai.gemini.api-key` | `GEMINI_API_KEY` | Empty (offline fallback) | Optional Gemini key for live AI & embeddings |
| `ai.gemini.model` | `GEMINI_MODEL` | `gemini-2.5-flash` | Gemini text generation model |
| `ai.gemini.embedding-model` | `GEMINI_EMBEDDING_MODEL` | `text-embedding-004` | Gemini vector embedding model |

### Run the Application

Create the MySQL database if it does not exist:

```sql
CREATE DATABASE IF NOT EXISTS teamosdb;
```

Start the server using the Maven wrapper:

```powershell
.\mvnw.cmd spring-boot:run
```

---

## Security & Access Control

### Authentication

* `POST /api/auth/signup` and `POST /api/auth/login` are publicly accessible.
* All other endpoints require `Authorization: Bearer <accessToken>`.
* Passwords are hashed with BCrypt and capped at **72 UTF-8 bytes** (BCrypt's input limit).
* Emails are trimmed and lowercased during signup, login, and workspace member lookup.
* CORS allows `GET`, `POST`, `PUT`, `PATCH`, `DELETE`, `OPTIONS` with headers `Authorization`, `Content-Type`, `Accept`.

### Workspace Role Permissions (`WorkspaceRole`)

| Action | `OWNER` | `ADMIN` | `MEMBER` | `VIEWER` | Non-Member |
| --- | :---: | :---: | :---: | :---: | :---: |
| View workspace & members | Yes | Yes | Yes | Yes | `404` |
| Update workspace details | Yes | Yes | `403` | `403` | `404` |
| Add member (as `MEMBER`) | Yes | Yes | `403` | `403` | `404` |
| Update `MEMBER`/`VIEWER` role | Yes | Yes | `403` | `403` | `404` |
| Promote/modify `ADMIN` role | Yes | `403` | `403` | `403` | `404` |
| Remove `MEMBER`/`VIEWER` | Yes | Yes | `403` | `403` | `404` |
| Remove `ADMIN` | Yes | `403` | `403` | `403` | `404` |
| Leave workspace (self-remove) | `409` | Yes | Yes | Yes | `404` |
| Transfer workspace ownership | Yes | `403` | `403` | `403` | `404` |
| Delete workspace | Yes | `403` | `403` | `403` | `404` |
| View/list projects | Yes | Yes | Yes | Yes | `404` |
| Create/update/delete project | Yes | Yes | `403` | `403` | `404` |
| View/filter tasks, subtasks & comments | Yes | Yes | Yes | Yes | `404` |
| Create/update/assign tasks, subtasks & comments | Yes | Yes | Yes | `403` | `404` |
| Delete task or comment | Yes | Yes | Creator/Author only | `403` | `404` |
| View activity feed & chat | Yes | Yes | Yes | Yes | `404` |
| Send workspace chat / DMs | Yes | Yes | Yes | Yes | `404` |
| View meetings, docs & versions | Yes | Yes | Yes | Yes | `404` |
| RSVP to meetings | Yes | Yes | Yes | Yes | `404` |
| Create/edit meetings, action items & docs | Yes | Yes | Yes | `403` | `404` |
| Delete meeting or document | Yes | Yes | Organizer/Creator only | `403` | `404` |

> Non-members receive `404 Workspace not found` to avoid leaking the existence of workspaces they do not belong to.

---

## API Reference

### 1. Authentication (`/api/auth`)

#### `POST /api/auth/signup` — `201 Created`
Register a new user account and receive a JWT.

**Request Body**
```json
{
  "name": "Ada Lovelace",
  "email": "ada@example.com",
  "password": "strongpassword"
}
```
*Validation*: `name` (`@NotBlank`, max 100), `email` (`@NotBlank`, `@Email`, max 254), `password` (`@NotBlank`, min 8, max 72 chars / max 72 UTF-8 bytes).

**Response**
```json
{
  "accessToken": "<jwt>",
  "tokenType": "Bearer",
  "expiresIn": 3600
}
```

#### `POST /api/auth/login` — `200 OK`
Authenticate an existing user and receive a JWT.

**Request Body**
```json
{
  "email": "ada@example.com",
  "password": "strongpassword"
}
```

**Response**: Same `AuthResponse` JSON as signup.

---

### 2. Workspaces & Members (`/api/v1/workspaces`)

All endpoints require `Authorization: Bearer <token>`.

| Method | Path | Status | Description |
| --- | --- | --- | --- |
| `POST` | `/api/v1/workspaces` | `201` | Create workspace (creator becomes `OWNER`) |
| `GET` | `/api/v1/workspaces` | `200` | List workspaces the authenticated user belongs to |
| `GET` | `/api/v1/workspaces/{workspaceId}` | `200` | Get workspace details |
| `PATCH` | `/api/v1/workspaces/{workspaceId}` | `200` | Partial update of `name` and/or `description` |
| `GET` | `/api/v1/workspaces/{workspaceId}/members` | `200` | List members in a workspace |
| `POST` | `/api/v1/workspaces/{workspaceId}/members` | `201` | Add an existing registered user by `email` as `MEMBER` |
| `PATCH` | `/api/v1/workspaces/{workspaceId}/members/{userId}` | `200` | Update a member's `role` (`ADMIN`, `MEMBER`, or `VIEWER`) |
| `DELETE` | `/api/v1/workspaces/{workspaceId}/members/{userId}` | `204` | Remove a member or leave the workspace |
| `PATCH` | `/api/v1/workspaces/{workspaceId}/owner` | `200` | Transfer workspace ownership (`OWNER` only; previous owner becomes `ADMIN`) |
| `DELETE` | `/api/v1/workspaces/{workspaceId}` | `204` | Delete workspace, its members, and its projects (`OWNER` only) |

**Example Create Workspace Request**
```json
{
  "name": "Engineering",
  "description": "Core platform team"
}
```

**Example Workspace Response**
```json
{
  "id": 1,
  "name": "Engineering",
  "description": "Core platform team",
  "ownerId": 10,
  "createdAt": "2026-12-04T10:00:00",
  "updatedAt": "2026-12-04T10:00:00"
}
```

---

### 3. Projects (`/api/v1`)

All endpoints require `Authorization: Bearer <token>`.

| Method | Path | Status | Description |
| --- | --- | --- | --- |
| `POST` | `/api/v1/workspaces/{workspaceId}/projects` | `201` | Create project (starts in `PLANNING` status) |
| `GET` | `/api/v1/workspaces/{workspaceId}/projects` | `200` | List all projects in the workspace |
| `GET` | `/api/v1/projects/{projectId}` | `200` | Get project details |
| `PATCH` | `/api/v1/projects/{projectId}` | `200` | Partial update (`name`, `description`, `status`, `startDate`, `dueDate`) |
| `DELETE` | `/api/v1/projects/{projectId}` | `204` | Delete project |

**Example Create Project Request**
```json
{
  "name": "TeamOS v1",
  "description": "Initial API release",
  "startDate": "2026-12-01",
  "dueDate": "2026-12-31"
}
```

**Example Project Response**
```json
{
  "id": 100,
  "name": "TeamOS v1",
  "description": "Initial API release",
  "workspaceId": 1,
  "createdBy": 10,
  "createdByName": "Ada Lovelace",
  "status": "PLANNING",
  "startDate": "2026-12-01",
  "dueDate": "2026-12-31",
  "createdAt": "2026-12-04T10:00:00",
  "updatedAt": "2026-12-04T10:00:00"
}
```

---

### 4. Tasks, Subtasks & Comments (`/api/v1`)

All endpoints require `Authorization: Bearer <token>`.

| Method | Path | Status | Description |
| --- | --- | --- | --- |
| `POST` | `/api/v1/projects/{projectId}/tasks` | `201` | Create task (or subtask with `parentTaskId`) |
| `GET` | `/api/v1/projects/{projectId}/tasks` | `200` | List/filter tasks (`status`, `priority`, `assigneeId`, `search`) |
| `GET` | `/api/v1/tasks/{taskId}` | `200` | Get task details (with subtask & comment counts) |
| `PATCH` | `/api/v1/tasks/{taskId}` | `200` | Partial update (`title`, `description`, `status`, `priority`, `dueDate`) |
| `PATCH` | `/api/v1/tasks/{taskId}/assign` | `200` | Assign or unassign task (`assigneeId`) |
| `DELETE` | `/api/v1/tasks/{taskId}` | `204` | Delete task, its subtasks, and its comments |
| `POST` | `/api/v1/tasks/{taskId}/subtasks` | `201` | Create a subtask under `{taskId}` |
| `GET` | `/api/v1/tasks/{taskId}/subtasks` | `200` | List subtasks under `{taskId}` |
| `GET` | `/api/v1/workspaces/{workspaceId}/tasks/my` | `200` | List tasks assigned to the authenticated user in a workspace |
| `POST` | `/api/v1/tasks/{taskId}/comments` | `201` | Add comment to a task |
| `GET` | `/api/v1/tasks/{taskId}/comments` | `200` | List comments on a task |
| `DELETE` | `/api/v1/tasks/{taskId}/comments/{commentId}` | `204` | Delete comment |

---

### 5. Team Collaboration & Real-Time Updates (`/api/v1` & STOMP `/ws`)

| Method / Channel | Path | Status | Description |
| --- | --- | --- | --- |
| `GET` | `/api/v1/workspaces/{workspaceId}/activity` | `200` | Workspace activity feed |
| `GET` | `/api/v1/projects/{projectId}/activity` | `200` | Project activity history |
| `GET` | `/api/v1/notifications` | `200` | List notifications (`?unreadOnly=true` optional) |
| `GET` | `/api/v1/notifications/unread-count` | `200` | Unread notification count |
| `PATCH` | `/api/v1/notifications/{notificationId}/read` | `200` | Mark single notification as read |
| `PATCH` | `/api/v1/notifications/read-all` | `200` | Mark all notifications as read |
| `GET` | `/api/v1/workspaces/{workspaceId}/chat/messages` | `200` | Latest workspace chat history |
| `POST` | `/api/v1/workspaces/{workspaceId}/chat/messages` | `201` | Send workspace chat message |
| `GET` | `/api/v1/workspaces/{workspaceId}/chat/direct/{userId}` | `200` | Direct message history with user |
| `POST` | `/api/v1/workspaces/{workspaceId}/chat/direct/{userId}` | `201` | Send direct message to user |
| `STOMP` | `/ws` (native) / `/ws-sockjs` (SockJS) | — | Live `/topic/workspaces/{id}/activity`, `/topic/workspaces/{id}/chat`, `/user/queue/notifications`, `/user/queue/direct-messages` |

---

### 6. Meetings (`/api/v1`)

| Method | Path | Status | Description |
| --- | --- | --- | --- |
| `POST` | `/api/v1/workspaces/{workspaceId}/meetings` | `201` | Schedule meeting & invite workspace members |
| `GET` | `/api/v1/workspaces/{workspaceId}/meetings` | `200` | List meetings (`?projectId=...` optional) |
| `GET` | `/api/v1/meetings/{meetingId}` | `200` | Get meeting details, attendees & action items |
| `PATCH` | `/api/v1/meetings/{meetingId}` | `200` | Update details, agenda, notes, outcomes, status |
| `DELETE` | `/api/v1/meetings/{meetingId}` | `204` | Delete meeting |
| `POST` | `/api/v1/meetings/{meetingId}/attendees` | `200` | Invite additional workspace members |
| `PATCH` | `/api/v1/meetings/{meetingId}/rsvp` | `200` | Update current user's RSVP (`INVITED`, `ACCEPTED`, `DECLINED`) |
| `DELETE` | `/api/v1/meetings/{meetingId}/attendees/{userId}` | `204` | Remove attendee |
| `POST` | `/api/v1/meetings/{meetingId}/action-items` | `201` | Add follow-up action item |
| `PATCH` | `/api/v1/meetings/{meetingId}/action-items/{itemId}` | `200` | Update or toggle completion of action item |
| `DELETE` | `/api/v1/meetings/{meetingId}/action-items/{itemId}` | `204` | Delete action item |

---

### 7. Documents & Version History (`/api/v1`)

| Method | Path | Status | Description |
| --- | --- | --- | --- |
| `POST` | `/api/v1/workspaces/{workspaceId}/documents` | `201` | Create document (saves `v1` snapshot) |
| `GET` | `/api/v1/workspaces/{workspaceId}/documents` | `200` | Search documents (`?projectId=...&search=...`) |
| `GET` | `/api/v1/documents/{documentId}` | `200` | Get document details |
| `PATCH` | `/api/v1/documents/{documentId}` | `200` | Update document (auto-creates new version on title/content edit) |
| `DELETE` | `/api/v1/documents/{documentId}` | `204` | Delete document and its version history |
| `GET` | `/api/v1/documents/{documentId}/versions` | `200` | List version history (`versionNumber DESC`) |
| `POST` | `/api/v1/documents/{documentId}/versions/{versionNumber}/restore` | `200` | Restore historical version as a new version |

---

### 8. TeamPilot AI Assistant (`/api/v1/ai`)

Works with **Google Gemini API** when `GEMINI_API_KEY` is configured, and automatically falls back to deterministic `local-heuristic` analysis when no API key is set.

| Method | Path | Status | Description |
| --- | --- | --- | --- |
| `POST` | `/api/v1/ai/projects/{projectId}/insights` | `200` | Project completion metrics, overdue/at-risk tasks, risks & next actions |
| `POST` | `/api/v1/ai/projects/{projectId}/ask` | `200` | Answer a question using live project tasks, meetings & documents |
| `POST` | `/api/v1/ai/meetings/{meetingId}/summarize` | `200` | Summarize meeting, extract decisions & action items (`createActionItems` flag) |
| `POST` | `/api/v1/ai/projects/{projectId}/tasks/suggest` | `200` | Suggest task title, description, priority, deadline & subtasks from a prompt |
| `POST` | `/api/v1/ai/tasks/{taskId}/breakdown` | `200` | Break task into subtasks (`createSubtasks` flag to persist in MySQL) |

---

### 9. Semantic Search & RAG Knowledge Base (`/api/v1/workspaces/{workspaceId}/search`)

Vectors are stored in MySQL (`knowledge_vectors`) and kept synchronized automatically via `AFTER_COMMIT` events whenever workspaces, projects, tasks, task comments, meetings, documents, or workspace chat messages are created, updated, or deleted (direct messages stay private). Embeddings use Google Gemini `text-embedding-004` when `GEMINI_API_KEY` is configured and fall back to deterministic `local-semantic-v1` embeddings offline.

| Method | Path | Status | Description |
| --- | --- | --- | --- |
| `POST` | `/api/v1/workspaces/{workspaceId}/search/reindex` | `200` | Backfill/reindex all workspace entities into `knowledge_vectors` |
| `POST` | `/api/v1/workspaces/{workspaceId}/search/semantic` | `200` | Natural-language semantic search (`query`, optional `projectId`, `sourceTypes`, `limit`) |
| `POST` | `/api/v1/workspaces/{workspaceId}/search/rag` | `200` | Retrieve top matching context and generate a cited RAG answer (`gemini-rag` / `local-rag`) |

---

### 10. Error Response Format

All handled errors (authentication, authorization, validation, domain conflicts, and `ResponseStatusException`) return a consistent `ApiError` JSON payload:

```json
{
  "timestamp": "2026-12-04T08:42:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Request validation failed",
  "path": "/api/auth/signup",
  "details": {
    "email": "must be a well-formed email address"
  }
}
```

---

## Testing

The test suite includes unit tests and Spring MVC slice tests (`@WebMvcTest` with real JWT security filter chain wiring):

* `JwtServiceTest` — JWT generation & validation
* `AuthServiceTest` / `AuthControllerTest` — signup, login, validation, duplicate email, credential errors
* `WorkspaceServiceImplTest` / `WorkspaceControllerTest` — workspace CRUD, member management, RBAC checks, 401/403/404/409 responses
* `ProjectServiceImplTest` / `ProjectControllerTest` — project CRUD, RBAC checks, date validation
* `TaskServiceImplTest` / `TaskControllerTest` — task CRUD, filtering, assignment, subtasks, comments, RBAC checks
* `ActivityServiceImplTest` / `NotificationServiceImplTest` / `ChatServiceImplTest` / `CollaborationControllerTest` — activity feed, notifications, chat, DMs
* `MeetingServiceImplTest` / `MeetingControllerTest` — meetings, invites, RSVP, action items
* `DocumentServiceImplTest` / `DocumentControllerTest` — documents, search, version history, restore
* `TeamPilotAiServiceImplTest` / `AiAssistantControllerTest` — project insights, Q&A, meeting summarization, task suggestion & breakdown
* `HybridEmbeddingServiceTest` / `SemanticSearchServiceImplTest` / `SemanticSearchControllerTest` — local semantic vectors, workspace reindexing, similarity ranking, RAG citations, and MVC endpoints
* `TeamOsApplicationTests` — full Spring Boot context load (requires a running MySQL database)

Run all unit and controller tests without needing a live MySQL instance:

```powershell
.\mvnw.cmd test "-Dtest=!TeamOsApplicationTests"
```

Run the full test suite (when MySQL is running and configured):

```powershell
.\mvnw.cmd test
```

---

## Roadmap / Planned Enhancements

* **Semantic Search & Vector DB (RAG)**: Embeddings and natural-language search across projects, tasks, meetings, and documents.
* **User Management**: Authenticated user profile endpoint (`/api/v1/me`) and refresh tokens.
* **Database Migrations**: Flyway or Liquibase migrations instead of `ddl-auto=update` for production deployments.
