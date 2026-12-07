# TeamOS — Complete Postman Testing Guide

This guide walks you step-by-step through testing **every feature built so far** (Authentication, Workspaces, Members, Ownership Transfer, Projects, Tasks, Subtasks, Filters, Comments, Activity Feed, Notifications, Chat/WebSockets, Meetings, Documents & Version History, and Cleanup/Deletion) in **Postman** against your running Spring Boot + MySQL backend.

---

## 1. Prerequisites & Starting the Server

1. **Ensure MySQL is running** and the schema exists:
   ```sql
   CREATE DATABASE IF NOT EXISTS teamosdb;
   ```
   *(Configured in `src/main/resources/application.properties` at `jdbc:mysql://localhost:3306/teamosdb`, user `root`.)*

2. **Start the Spring Boot application** from `E:\TOS\TeamOS`:
   ```powershell
   .\mvnw.cmd spring-boot:run
   ```
   Wait until you see `Started TeamOsApplication`. The server runs on **`http://localhost:8080`**.

---

## 2. Postman Environment Setup

Create a Postman Environment named **`TeamOS Local`** with these variables:

| Variable | Initial Value | Purpose |
| --- | --- | --- |
| `baseUrl` | `http://localhost:8080` | API base URL |
| `ownerToken` | *(leave blank)* | JWT for User 1 (Workspace `OWNER`) |
| `memberToken` | *(leave blank)* | JWT for User 2 (`MEMBER` / later `ADMIN` or `OWNER`) |
| `viewerToken` | *(leave blank)* | JWT for User 3 (`VIEWER`) |
| `workspaceId` | *(leave blank)* | Created workspace ID |
| `memberUserId` | *(leave blank)* | User 2's ID |
| `viewerUserId` | *(leave blank)* | User 3's ID |
| `projectId` | *(leave blank)* | Created project ID |
| `taskId` | *(leave blank)* | Created parent task ID |
| `subtaskId` | *(leave blank)* | Created subtask ID |
| `commentId` | *(leave blank)* | Created comment ID |
| `notificationId` | *(leave blank)* | Notification ID from Inbox |
| `meetingId` | *(leave blank)* | Created meeting ID |
| `actionItemId` | *(leave blank)* | Created meeting action item ID |
| `documentId` | *(leave blank)* | Created document ID |

> Select **`TeamOS Local`** in the top-right environment dropdown in Postman before sending requests.

### Auth Header Rule
For every request under `/api/v1/**`, set **Authorization** -> **Type: Bearer Token** -> **Token: `{{ownerToken}}`** (or `{{memberToken}}` / `{{viewerToken}}` when testing role permissions).

---

## 3. Step-by-Step Postman Test Flow

Run the steps in order so IDs and tokens chain cleanly.

---

### Part A — Authentication (`/api/auth`)

#### A1. Sign Up User 1 (Owner)
* **Method & URL:** `POST {{baseUrl}}/api/auth/signup`
* **Auth:** None
* **Body (`raw` -> `JSON`):**
  ```json
  {
    "name": "Ada Lovelace",
    "email": "ada@teamos.dev",
    "password": "Password123!"
  }
  ```
* **Postman Post-response Script** (saves token automatically):
  ```javascript
  const data = pm.response.json();
  if (data.accessToken) {
      pm.environment.set("ownerToken", data.accessToken);
  }
  ```
* **Expected:** `201 Created` with `accessToken`, `tokenType: "Bearer"`, `expiresIn: 3600`.

#### A2. Sign Up User 2 (Team Member)
* **Method & URL:** `POST {{baseUrl}}/api/auth/signup`
  ```json
  {
    "name": "Grace Hopper",
    "email": "grace@teamos.dev",
    "password": "Password123!"
  }
  ```
* **Post-response Script:**
  ```javascript
  const data = pm.response.json();
  if (data.accessToken) {
      pm.environment.set("memberToken", data.accessToken);
  }
  ```
* **Expected:** `201 Created`.

#### A3. Sign Up User 3 (Viewer)
* **Method & URL:** `POST {{baseUrl}}/api/auth/signup`
* **Body (`raw` -> `JSON`):**
  ```json
  {
    "name": "Alan Turing",
    "email": "alan@teamos.dev",
    "password": "Password123!"
  }
  ```
* **Post-response Script:**
  ```javascript
  const data = pm.response.json();
  if (data.accessToken) {
      pm.environment.set("viewerToken", data.accessToken);
  }
  ```
* **Expected:** `201 Created`.

#### A4. Login (Verify Existing User)
* **Method & URL:** `POST {{baseUrl}}/api/auth/login`
* **Body (`raw` -> `JSON`):**
  ```json
  {
    "email": "ADA@teamos.dev",
    "password": "Password123!"
  }
  ```
* **Expected:** `200 OK` with fresh `accessToken` (note uppercase email is normalized).

#### A5. Auth Negative Checks
* Duplicate signup (`ada@teamos.dev`) -> **`409 Conflict`**
* Wrong password on login -> **`401 Unauthorized`**
* Blank name / bad email / password < 8 chars -> **`400 Bad Request`** with `details` field errors
* Calling `GET {{baseUrl}}/api/v1/workspaces` without `Authorization` header -> **`401 Unauthorized`**

---

### Part B — Workspaces & Members (`/api/v1/workspaces`)

#### B1. Create Workspace (as Owner)
* **Method & URL:** `POST {{baseUrl}}/api/v1/workspaces`
* **Auth:** Bearer `{{ownerToken}}`
* **Body (`raw` -> `JSON`):**
  ```json
  {
    "name": "Core Engineering",
    "description": "TeamOS backend & AI platform"
  }
  ```
* **Post-response Script:**
  ```javascript
  const data = pm.response.json();
  if (data.id) {
      pm.environment.set("workspaceId", data.id);
  }
  ```
* **Expected:** `201 Created` (`ownerId` matches Ada's user ID).

#### B2. List My Workspaces
* **Method & URL:** `GET {{baseUrl}}/api/v1/workspaces`
* **Auth:** Bearer `{{ownerToken}}`
* **Expected:** `200 OK`, array containing `"Core Engineering"`.
* **Check:** Call with `{{memberToken}}` before Grace is added -> `200 OK`, empty `[]`.

#### B3. Get Workspace Details
* **Method & URL:** `GET {{baseUrl}}/api/v1/workspaces/{{workspaceId}}`
* **Auth:** Bearer `{{ownerToken}}` -> **`200 OK`**.
* **Negative Check:** Call with `{{memberToken}}` before Grace is added -> **`404 Not Found`** (`"Workspace not found"`).

#### B4. Update Workspace
* **Method & URL:** `PATCH {{baseUrl}}/api/v1/workspaces/{{workspaceId}}`
* **Auth:** Bearer `{{ownerToken}}`
* **Body (`raw` -> `JSON`):**
  ```json
  {
    "name": "Core Platform",
    "description": "Updated workspace description"
  }
  ```
* **Expected:** `200 OK` with updated `name` and `description`.
* **Negative Check:** Empty body `{}` -> **`400 Bad Request`**.

#### B5. Add Workspace Members (Grace & Alan)
1. **Add Grace:**
   * **Method & URL:** `POST {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/members`
   * **Auth:** Bearer `{{ownerToken}}`
   * **Body:**
     ```json
     {
       "email": "grace@teamos.dev"
     }
     ```
   * **Post-response Script:**
     ```javascript
     const data = pm.response.json();
     if (data.userId) {
         pm.environment.set("memberUserId", data.userId);
     }
     ```
   * **Expected:** `201 Created`, `role: "MEMBER"`.

2. **Add Alan:**
   * Repeat with `"email": "alan@teamos.dev"`, saving `data.userId` to `viewerUserId`.
   * **Negative Check:** Re-adding `grace@teamos.dev` -> **`409 Conflict`**.

#### B6. List Workspace Members
* **Method & URL:** `GET {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/members`
* **Auth:** Bearer `{{memberToken}}` (any member can list)
* **Expected:** `200 OK` with 3 members: Ada (`OWNER`), Grace (`MEMBER`), Alan (`MEMBER`).

#### B7. Update Member Roles (Set Alan to `VIEWER`, Grace to `ADMIN` then back to `MEMBER`)
* **Method & URL:** `PATCH {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/members/{{viewerUserId}}`
* **Auth:** Bearer `{{ownerToken}}`
* **Body:**
  ```json
  {
    "role": "VIEWER"
  }
  ```
* **Expected:** `200 OK`, Alan's `role` is now `"VIEWER"`.
* **Negative Checks:**
  * Call as Grace (`{{memberToken}}`) trying to update a workspace -> **`403 Forbidden`**.
  * Try setting `"role": "OWNER"` here -> **`400 Bad Request`** (`"Ownership transfer requires a separate operation"`).

#### B8. Check MySQL Data (Workspaces & Members)
```sql
SELECT * FROM app_users;
SELECT * FROM workspaces;
SELECT * FROM workspace_members;
```

---

### Part C — Projects (`/api/v1`)

#### C1. Create Project (as Owner/Admin)
* **Method & URL:** `POST {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/projects`
* **Auth:** Bearer `{{ownerToken}}`
* **Body (`raw` -> `JSON`):**
  ```json
  {
    "name": "TeamOS API v1",
    "description": "Core backend APIs",
    "startDate": "2026-12-01",
    "dueDate": "2026-12-31"
  }
  ```
* **Post-response Script:**
  ```javascript
  const data = pm.response.json();
  if (data.id) {
      pm.environment.set("projectId", data.id);
  }
  ```
* **Expected:** `201 Created`, `status: "PLANNING"`, `createdByName: "Ada Lovelace"`.
* **Negative Checks:**
  * Call as Grace (`{{memberToken}}`) -> **`403 Forbidden`**.
  * Send `dueDate` before `startDate` -> **`400 Bad Request`** (`"Due date cannot be before start date"`).

#### C2. Get All Projects in Workspace
* **Method & URL:** `GET {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/projects`
* **Auth:** Bearer `{{viewerToken}}` (all roles can read)
* **Expected:** `200 OK`, array containing `"TeamOS API v1"`.

#### C3. Get Project Details
* **Method & URL:** `GET {{baseUrl}}/api/v1/projects/{{projectId}}`
* **Auth:** Bearer `{{memberToken}}`
* **Expected:** `200 OK` with full project fields.

#### C4. Update Project (Name, Description, Status, Dates)
* **Method & URL:** `PATCH {{baseUrl}}/api/v1/projects/{{projectId}}`
* **Auth:** Bearer `{{ownerToken}}`
* **Body (`raw` -> `JSON`):**
  ```json
  {
    "name": "TeamOS Backend v1",
    "description": "Updated scope for release",
    "status": "ACTIVE",
    "startDate": "2026-12-05",
    "dueDate": "2027-01-15"
  }
  ```
* **Expected:** `200 OK`, `status: "ACTIVE"`.
  *(Valid statuses: `PLANNING`, `ACTIVE`, `ON_HOLD`, `COMPLETED`, `ARCHIVED`.)*
* **Negative Check:** Call as `{{memberToken}}` or `{{viewerToken}}` -> **`403 Forbidden`**.

#### C5. Check MySQL Data (Projects)
```sql
SELECT * FROM projects;
```

---

### Part D — Tasks, Subtasks, Filters & Comments (`/api/v1`)

#### D1. Create Task (as Member or Owner)
* **Method & URL:** `POST {{baseUrl}}/api/v1/projects/{{projectId}}/tasks`
* **Auth:** Bearer `{{memberToken}}` *(Members can create tasks!)*
* **Body (`raw` -> `JSON`):**
  ```json
  {
    "title": "Build JWT Auth Filter",
    "description": "Configure stateless Bearer token authentication",
    "priority": "HIGH",
    "dueDate": "2026-12-20",
    "assigneeId": {{memberUserId}}
  }
  ```
* **Post-response Script:**
  ```javascript
  const data = pm.response.json();
  if (data.id) {
      pm.environment.set("taskId", data.id);
  }
  ```
* **Expected:** `201 Created`, `status: "TODO"`, `priority: "HIGH"`, `assigneeName: "Grace Hopper"`, `subtaskCount: 0`, `commentCount: 0`.
* **Negative Check:** Call as `{{viewerToken}}` -> **`403 Forbidden`** (`"Viewers cannot modify tasks"`).

#### D2. Create Subtask Under Task
* **Method & URL:** `POST {{baseUrl}}/api/v1/tasks/{{taskId}}/subtasks`
* **Auth:** Bearer `{{ownerToken}}`
* **Body (`raw` -> `JSON`):**
  ```json
  {
    "title": "Write MockMvc security tests",
    "description": "Verify 401 and 403 JSON responses",
    "priority": "MEDIUM",
    "dueDate": "2026-12-18",
    "assigneeId": {{memberUserId}}
  }
  ```
* **Post-response Script:**
  ```javascript
  const data = pm.response.json();
  if (data.id) {
      pm.environment.set("subtaskId", data.id);
  }
  ```
* **Expected:** `201 Created`, `parentTaskId` equals `{{taskId}}`.

#### D3. View Subtasks
* **Method & URL:** `GET {{baseUrl}}/api/v1/tasks/{{taskId}}/subtasks`
* **Auth:** Bearer `{{viewerToken}}`
* **Expected:** `200 OK`, returns array containing `"Write MockMvc security tests"`.

#### D4. Update Task (Title, Description, Status, Priority, Deadline)
* **Method & URL:** `PATCH {{baseUrl}}/api/v1/tasks/{{taskId}}`
* **Auth:** Bearer `{{memberToken}}`
* **Body (`raw` -> `JSON`):**
  ```json
  {
    "title": "Build JWT Auth & Exception Filter",
    "status": "IN_PROGRESS",
    "priority": "URGENT",
    "dueDate": "2026-12-22"
  }
  ```
* **Expected:** `200 OK`, `status: "IN_PROGRESS"`, `priority: "URGENT"`.
  *(Valid statuses: `TODO`, `IN_PROGRESS`, `IN_REVIEW`, `DONE`; valid priorities: `LOW`, `MEDIUM`, `HIGH`, `URGENT`.)*

#### D5. Assign / Reassign / Unassign Task
* **Method & URL:** `PATCH {{baseUrl}}/api/v1/tasks/{{taskId}}/assign`
* **Auth:** Bearer `{{ownerToken}}`
* **Body (assign to Alan):**
  ```json
  {
    "assigneeId": {{viewerUserId}}
  }
  ```
* **Expected:** `200 OK`, `assigneeName: "Alan Turing"`.
* **Unassign test:** Send `{"assigneeId": null}` -> `200 OK`, `assigneeId: null`, `assigneeName: null`.
* **Assign back to Grace:** Send `{"assigneeId": {{memberUserId}}}` -> `200 OK`.
* **Negative Check:** Send an ID of a user not in the workspace (e.g. `9999`) -> **`400 Bad Request`** (`"Assignee must be a member of the workspace"`).

#### D6. View & Filter Project Tasks
Try these combinations on `GET {{baseUrl}}/api/v1/projects/{{projectId}}/tasks`:
* **All tasks:** `GET {{baseUrl}}/api/v1/projects/{{projectId}}/tasks`
* **By status:** `GET {{baseUrl}}/api/v1/projects/{{projectId}}/tasks?status=IN_PROGRESS`
* **By priority:** `GET {{baseUrl}}/api/v1/projects/{{projectId}}/tasks?priority=URGENT`
* **By assignee:** `GET {{baseUrl}}/api/v1/projects/{{projectId}}/tasks?assigneeId={{memberUserId}}`
* **Combined filters + keyword search:**
  `GET {{baseUrl}}/api/v1/projects/{{projectId}}/tasks?status=IN_PROGRESS&priority=URGENT&assigneeId={{memberUserId}}&search=JWT`
* **Expected:** `200 OK` with matching tasks.

#### D7. View My Assigned Tasks in Workspace
* **Method & URL:** `GET {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/tasks/my`
* **Auth:** Bearer `{{memberToken}}`
* **Expected:** `200 OK`, returns all tasks in `{{workspaceId}}` assigned to Grace.

#### D8. Get Single Task Details
* **Method & URL:** `GET {{baseUrl}}/api/v1/tasks/{{taskId}}`
* **Auth:** Bearer `{{viewerToken}}`
* **Expected:** `200 OK`, `subtaskCount: 1`.

#### D9. Add & View Task Comments
1. **Add Comment (as Grace):**
   * **Method & URL:** `POST {{baseUrl}}/api/v1/tasks/{{taskId}}/comments`
   * **Auth:** Bearer `{{memberToken}}`
   * **Body:**
     ```json
     {
       "content": "JWT decoder and 401 handler are working cleanly."
     }
     ```
   * **Post-response Script:**
     ```javascript
     const data = pm.response.json();
     if (data.id) {
         pm.environment.set("commentId", data.id);
     }
     ```
   * **Expected:** `201 Created`.

2. **List Comments (any member, including Viewer):**
   * **Method & URL:** `GET {{baseUrl}}/api/v1/tasks/{{taskId}}/comments`
   * **Auth:** Bearer `{{viewerToken}}`
   * **Expected:** `200 OK`, array with Grace's comment.

3. **Delete Comment:**
   * **Method & URL:** `DELETE {{baseUrl}}/api/v1/tasks/{{taskId}}/comments/{{commentId}}`
   * **Auth:** Bearer `{{memberToken}}` (comment author) or `{{ownerToken}}` (`OWNER`/`ADMIN`)
   * **Expected:** `204 No Content`.

#### D10. Check MySQL Data (Tasks & Comments)
```sql
SELECT id, title, status, priority, assignee_id, parent_task_id, project_id FROM tasks;
SELECT * FROM task_comments;
```

---

### Part E — Deletion, Ownership Transfer & Cleanup Flow

Run these at the end so you also verify cascade deletes and ownership changes without wiping data prematurely.

#### E1. Delete Task (Cascades Subtasks & Comments)
* **Method & URL:** `DELETE {{baseUrl}}/api/v1/tasks/{{taskId}}`
* **Auth:** Bearer `{{memberToken}}` (Grace created it) or `{{ownerToken}}`
* **Expected:** `204 No Content`.
* **Verify in MySQL:** Both `{{taskId}}` and `{{subtaskId}}` are gone from `tasks` (no FK error).

#### E2. Transfer Workspace Ownership (Ada -> Grace)
* **Method & URL:** `PATCH {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/owner`
* **Auth:** Bearer `{{ownerToken}}` *(must be current OWNER)*
* **Body:**
  ```json
  {
    "newOwnerUserId": {{memberUserId}}
  }
  ```
* **Expected:** `200 OK`, `ownerId` is now Grace (`{{memberUserId}}`).
* **Verify members:** `GET {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/members` -> Grace is `OWNER`, Ada is now `ADMIN`.

#### E3. Remove Member / Leave Workspace
* **Remove Alan (as new Owner Grace):**
  * `DELETE {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/members/{{viewerUserId}}` with `{{memberToken}}` -> **`204 No Content`**.
* **Negative Check — Owner tries to remove self:**
  * `DELETE {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/members/{{memberUserId}}` with `{{memberToken}}` -> **`409 Conflict`** (`"Transfer ownership before removing the owner"`).
* **Ada leaves workspace (self-removal as `ADMIN`):**
  * `DELETE {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/members/<adaUserId>` with `{{ownerToken}}` -> **`204 No Content`**.

#### E4. Delete Project
* **Method & URL:** `DELETE {{baseUrl}}/api/v1/projects/{{projectId}}`
* **Auth:** Bearer `{{memberToken}}` *(Grace is now `OWNER`)*
* **Expected:** `204 No Content`.

#### E5. Delete Workspace
* **Method & URL:** `DELETE {{baseUrl}}/api/v1/workspaces/{{workspaceId}}`
* **Auth:** Bearer `{{memberToken}}` *(Grace is now `OWNER`)*
* **Expected:** `204 No Content`.
* **Verify in MySQL:** `workspaces`, `workspace_members`, `projects`, `tasks`, `task_comments`, `activity_events`, `notifications`, and `chat_messages` for that workspace are all cleanly deleted.

---

### Part F — Phase 3: Team Collaboration (Activity Feed, Notifications, Chat & WebSockets)

> **Tip:** Run Part F right after **Part D** (while your workspace, project, tasks, and members exist) and before **Part E** deletes them!

#### F1. Workspace Activity Feed
* **Method & URL:** `GET {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/activity`
* **Auth:** Bearer `{{ownerToken}}` (or `{{memberToken}}` / `{{viewerToken}}`)
* **Expected:** `200 OK`, returns chronological-newest-first list of events automatically logged by Parts B–D (`WORKSPACE_CREATED`, `MEMBER_ADDED`, `PROJECT_CREATED`, `TASK_CREATED`, `SUBTASK_CREATED`, `TASK_ASSIGNED`, `COMMENT_ADDED`, etc.).
* **Negative Check:** Non-member token -> **`404 Not Found`**.

#### F2. Project Activity History
* **Method & URL:** `GET {{baseUrl}}/api/v1/projects/{{projectId}}/activity`
* **Auth:** Bearer `{{memberToken}}`
* **Expected:** `200 OK`, returns only activity events tied to `{{projectId}}`.

#### F3. Notifications Inbox & Unread Count
*(Make sure Ada assigned a task or commented on Grace's task in Part D so Grace has unread notifications.)*
1. **Unread Count (as Grace):**
   * **Method & URL:** `GET {{baseUrl}}/api/v1/notifications/unread-count`
   * **Auth:** Bearer `{{memberToken}}`
   * **Expected:** `200 OK`, e.g. `{"unreadCount": 2}`.
2. **List Notifications (all & unread only):**
   * `GET {{baseUrl}}/api/v1/notifications` with `{{memberToken}}` -> **`200 OK`**
   * `GET {{baseUrl}}/api/v1/notifications?unreadOnly=true` with `{{memberToken}}` -> **`200 OK`**
   * Save one notification `id` into `notificationId` (or copy it from the response).
3. **Mark Single Notification as Read:**
   * **Method & URL:** `PATCH {{baseUrl}}/api/v1/notifications/{{notificationId}}/read`
   * **Auth:** Bearer `{{memberToken}}`
   * **Expected:** `200 OK`, `"read": true`, `"readAt"` populated.
4. **Mark All Notifications as Read:**
   * **Method & URL:** `PATCH {{baseUrl}}/api/v1/notifications/read-all`
   * **Auth:** Bearer `{{memberToken}}`
   * **Expected:** `200 OK`, `{"unreadCount": 0}`.

#### F4. Workspace Team Chat (REST)
1. **Send Workspace Message (as Ada):**
   * **Method & URL:** `POST {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/chat/messages`
   * **Auth:** Bearer `{{ownerToken}}`
   * **Body (`raw` -> `JSON`):**
     ```json
     {
       "content": "Hey team, Phase 3 collaboration is live!"
     }
     ```
   * **Expected:** `201 Created`, `type: "WORKSPACE_CHAT"`, `senderName: "Ada Lovelace"`.
2. **Get Workspace Chat History (as Grace):**
   * **Method & URL:** `GET {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/chat/messages`
   * **Auth:** Bearer `{{memberToken}}`
   * **Expected:** `200 OK`, returns messages in chronological order (`oldest -> newest`).

#### F5. Direct Messaging (REST)
1. **Send Direct Message (Ada -> Grace):**
   * **Method & URL:** `POST {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/chat/direct/{{memberUserId}}`
   * **Auth:** Bearer `{{ownerToken}}`
   * **Body (`raw` -> `JSON`):**
     ```json
     {
       "content": "Can you review the JWT task before standup?"
     }
     ```
   * **Expected:** `201 Created`, `type: "DIRECT_MESSAGE"`, `recipientId: {{memberUserId}}`.
   * **Bonus Check:** Call `GET {{baseUrl}}/api/v1/notifications/unread-count` as Grace (`{{memberToken}}`) -> unread count increased by `1` (`DIRECT_MESSAGE` notification).
2. **Get Direct Message History (as Grace):**
   * **Method & URL:** `GET {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/chat/direct/<adaUserId>`
   * **Auth:** Bearer `{{memberToken}}`
   * **Expected:** `200 OK`, returns conversation between Ada and Grace.
3. **Negative Check — Self-DM:**
   * Send DM to your own `userId` -> **`400 Bad Request`** (`"Cannot send a direct message to yourself"`).

#### F6. Real-Time WebSocket / STOMP Testing
You can test real-time delivery in **either** Postman (WebSocket request) or your React frontend:

* **Option A — Postman WebSocket Request (`ws://localhost:8080/ws`):**
  1. In Postman click **New -> WebSocket**, enter `ws://localhost:8080/ws`, and click **Connect**.
  2. Send a STOMP `CONNECT` frame *(note: STOMP frames end with a null byte `\u0000`)*:
     ```text
     CONNECT
     accept-version:1.2
     Authorization:Bearer <paste_grace_jwt_here>

     \u0000
     ```
     *(In Postman WebSocket message composer, if `\u0000` is sent as literal text, using Option B in the React UI is much easier for STOMP framing!)*
* **Option B — Live Test via React Frontend (`http://localhost:5173`) + Postman:**
  1. Open `http://localhost:5173` in Chrome (signed in as Grace) and open the **Team Chat** tab (verify the header badge shows **`● Live`**).
  2. In Postman, send `POST {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/chat/messages` as Ada -> the message appears **instantly** in Grace's browser without refreshing!
  3. In Postman, assign a task to Grace or send a DM -> Grace's **Inbox** unread badge increments **instantly** in real time!

#### F7. Check MySQL Data (Collaboration)
```sql
SELECT id, workspace_id, project_id, task_id, actor_id, type, summary, created_at FROM activity_events ORDER BY id DESC;
SELECT id, recipient_id, type, title, is_read, created_at FROM notifications ORDER BY id DESC;
SELECT id, workspace_id, sender_id, recipient_id, type, content, created_at FROM chat_messages ORDER BY id DESC;
```

---

### Part G — Phase 4: Meetings & Documents

> Run Part G while your workspace, project, and members exist (before Part E deletes them).

#### G1. Schedule Meeting & Invite Members
* **Method & URL:** `POST {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/meetings`
* **Auth:** Bearer `{{ownerToken}}`
* **Body (`raw` -> `JSON`):**
  ```json
  {
    "title": "Sprint Planning",
    "description": "Plan Phase 4 & Phase 5 work",
    "agenda": "1. Review tasks\n2. Assign owners",
    "scheduledAt": "2026-12-10T10:00:00",
    "durationMinutes": 45,
    "locationOrLink": "https://meet.google.com/abc-defg-hij",
    "projectId": {{projectId}},
    "attendeeIds": [{{memberUserId}}, {{viewerUserId}}]
  }
  ```
* **Post-response Script:**
  ```javascript
  const data = pm.response.json();
  if (data.id) {
      pm.environment.set("meetingId", data.id);
  }
  ```
* **Expected:** `201 Created` (`status: "SCHEDULED"`, 3 attendees; Grace & Alan also receive `MEETING_INVITED` notifications).
* **Negative Check:** Call as Alan (`{{viewerToken}}`) -> **`403 Forbidden`** (`"Viewers cannot modify meetings"`).

#### G2. List, View & Manage Attendees
* `GET {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/meetings` (optional `?projectId={{projectId}}`) -> **`200 OK`**
* `GET {{baseUrl}}/api/v1/meetings/{{meetingId}}` -> **`200 OK`**
* **Invite More Attendees:** `POST {{baseUrl}}/api/v1/meetings/{{meetingId}}/attendees` with `{"userIds": [{{memberUserId}}]}` -> **`200 OK`**
* **Remove Attendee:** `DELETE {{baseUrl}}/api/v1/meetings/{{meetingId}}/attendees/{{viewerUserId}}` -> **`204 No Content`**

#### G3. RSVP to Meeting (as Grace)
* **Method & URL:** `PATCH {{baseUrl}}/api/v1/meetings/{{meetingId}}/rsvp`
* **Auth:** Bearer `{{memberToken}}`
* **Body:**
  ```json
  {
    "status": "ACCEPTED"
  }
  ```
* **Expected:** `200 OK`, `status: "ACCEPTED"`.

#### G4. Update Meeting Notes, Outcomes & Status
* **Method & URL:** `PATCH {{baseUrl}}/api/v1/meetings/{{meetingId}}`
* **Auth:** Bearer `{{ownerToken}}`
* **Body:**
  ```json
  {
    "notes": "Confirmed API contracts and MySQL schema.",
    "outcomes": "Ready to start Phase 5 AI Assistant.",
    "status": "COMPLETED"
  }
  ```
* **Expected:** `200 OK`.

#### G5. Add & Complete Follow-Up Action Items
1. **Add Action Item:**
   * `POST {{baseUrl}}/api/v1/meetings/{{meetingId}}/action-items`
   * Body: `{"title": "Publish API spec", "assigneeId": {{memberUserId}}, "dueDate": "2026-12-15"}`
   * **Post-response Script:**
     ```javascript
     const data = pm.response.json();
     if (data.id) {
         pm.environment.set("actionItemId", data.id);
     }
     ```
   * **Expected:** `201 Created`.
2. **Toggle Completed:**
   * `PATCH {{baseUrl}}/api/v1/meetings/{{meetingId}}/action-items/{{actionItemId}}`
   * Body: `{"completed": true}` -> **`200 OK`**.
3. **Delete Action Item:**
   * `DELETE {{baseUrl}}/api/v1/meetings/{{meetingId}}/action-items/{{actionItemId}}` -> **`204 No Content`**.

#### G6. Create & Search Documents
1. **Create Document:**
   * **Method & URL:** `POST {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/documents`
   * **Auth:** Bearer `{{ownerToken}}`
   * **Body:**
     ```json
     {
       "title": "TeamOS Architecture RFC",
       "content": "# Overview\nInitial backend architecture.",
       "tags": "architecture,backend",
       "attachmentName": "architecture-diagram.png",
       "attachmentUrl": "https://storage.teamos.local/architecture-diagram.png",
       "projectId": {{projectId}}
     }
     ```
   * **Post-response Script:**
     ```javascript
     const data = pm.response.json();
     if (data.id) {
         pm.environment.set("documentId", data.id);
     }
     ```
   * **Expected:** `201 Created`, `currentVersion: 1`.
   * **Negative Check:** Call as Alan (`{{viewerToken}}`) -> **`403 Forbidden`** (`"Viewers cannot modify documents"`).
2. **Search & Get Documents:**
   * `GET {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/documents?search=architecture` -> **`200 OK`**
   * `GET {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/documents?projectId={{projectId}}` -> **`200 OK`**
   * `GET {{baseUrl}}/api/v1/documents/{{documentId}}` -> **`200 OK`**

#### G7. Update Document, View Version History & Restore
1. **Edit Document (creates v2):**
   * `PATCH {{baseUrl}}/api/v1/documents/{{documentId}}`
   * Body: `{"content": "# Overview\nUpdated with WebSockets and Meetings.", "changeSummary": "Added Phase 3 & 4 notes"}` -> **`200 OK`**, `currentVersion: 2`.
2. **List Versions:**
   * `GET {{baseUrl}}/api/v1/documents/{{documentId}}/versions` -> **`200 OK`** (`v2` and `v1`).
3. **Restore v1 (creates v3):**
   * `POST {{baseUrl}}/api/v1/documents/{{documentId}}/versions/1/restore` -> **`200 OK`**, `currentVersion: 3` with original v1 content.
4. **Delete Document & Meeting:**
   * `DELETE {{baseUrl}}/api/v1/documents/{{documentId}}` -> **`204 No Content`**
   * `DELETE {{baseUrl}}/api/v1/meetings/{{meetingId}}` -> **`204 No Content`**

#### G8. Check MySQL Data (Meetings & Documents)
```sql
SELECT id, title, status, scheduled_at, project_id FROM meetings ORDER BY id DESC;
SELECT meeting_id, user_id, status FROM meeting_attendees;
SELECT id, meeting_id, title, completed FROM meeting_action_items;
SELECT id, title, current_version, tags, project_id FROM documents ORDER BY id DESC;
SELECT id, document_id, version_number, change_summary FROM document_versions ORDER BY id DESC;
```

---

### Part H — Phase 5: TeamPilot AI Assistant (`/api/v1/ai`)

> Works immediately in `local-heuristic` mode with no external API key, or uses live **Google Gemini** (`provider: "gemini"`) if you set `GEMINI_API_KEY` before starting Spring Boot.

#### H1. AI Project Insights & Risk Detection
* **Method & URL:** `POST {{baseUrl}}/api/v1/ai/projects/{{projectId}}/insights`
* **Auth:** Bearer `{{ownerToken}}`
* **Body:** None
* **Expected:** `200 OK` with `completionPercentage`, `overdueTasks`, `unassignedHighPriorityTasks`, `executiveSummary`, `risks`, `delayedOrAtRiskTasks`, and `recommendedActions`.

#### H2. Ask TeamPilot a Question About a Project
* **Method & URL:** `POST {{baseUrl}}/api/v1/ai/projects/{{projectId}}/ask`
* **Auth:** Bearer `{{memberToken}}`
* **Body (`raw` -> `JSON`):**
  ```json
  {
    "question": "Which tasks are overdue or urgent?"
  }
  ```
* **Expected:** `200 OK` with `answer`, `referencedTaskIds`, and `suggestedNextSteps`.

#### H3. AI Meeting Summarizer & Action-Item Extractor
* **Method & URL:** `POST {{baseUrl}}/api/v1/ai/meetings/{{meetingId}}/summarize`
* **Auth:** Bearer `{{ownerToken}}`
* **Body (`raw` -> `JSON`):**
  ```json
  {
    "createActionItems": true
  }
  ```
* **Expected:** `200 OK` with `summary`, `keyDecisions`, `extractedActionItems`, and `createdActionItemsCount`.
* **Verify:** Call `GET {{baseUrl}}/api/v1/meetings/{{meetingId}}` -> the extracted action items are now saved in `actionItems`.
* **Negative Check:** Call with `{"createActionItems": true}` as `{{viewerToken}}` -> **`403 Forbidden`**.

#### H4. AI Task Planner (Suggest Title, Priority, Deadline & Subtasks)
* **Method & URL:** `POST {{baseUrl}}/api/v1/ai/projects/{{projectId}}/tasks/suggest`
* **Auth:** Bearer `{{memberToken}}`
* **Body (`raw` -> `JSON`):**
  ```json
  {
    "prompt": "urgent fix for production token refresh race condition"
  }
  ```
* **Expected:** `200 OK` with `suggestedTitle`, `suggestedDescription`, `recommendedPriority` (`URGENT`), `recommendedDueDate`, and `suggestedSubtasks`.

#### H5. AI Task Breakdown (Auto-Create Subtasks)
* **Method & URL:** `POST {{baseUrl}}/api/v1/ai/tasks/{{taskId}}/breakdown`
* **Auth:** Bearer `{{memberToken}}`
* **Body (`raw` -> `JSON`):**
  ```json
  {
    "createSubtasks": true
  }
  ```
* **Expected:** `200 OK` with `suggestedSubtasks` and `createdSubtaskIds`.
* **Verify:** Call `GET {{baseUrl}}/api/v1/tasks/{{taskId}}/subtasks` -> all generated subtasks are saved in MySQL under `{{taskId}}`.

---

### Part I — Phase 6: Semantic Search & RAG (`/api/v1/workspaces/{{workspaceId}}/search`)

> Vectors are persisted in MySQL (`knowledge_vectors`) and automatically updated whenever projects, tasks, task comments, meetings, documents, or workspace chat messages change (DMs are excluded). Works in `local-semantic-v1` + `local-rag` mode offline, or with Gemini `text-embedding-004` + `gemini-rag` when `GEMINI_API_KEY` is configured.

#### I1. Reindex Existing Workspace Knowledge
* **Method & URL:** `POST {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/search/reindex`
* **Auth:** Bearer `{{ownerToken}}`
* **Body:** None
* **Expected:** `200 OK` with `workspaceId`, `indexedCount`, and `embeddingModel` (`local-semantic-v1` or `text-embedding-004`).

#### I2. Semantic Search Across Workspace Entities
* **Method & URL:** `POST {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/search/semantic`
* **Auth:** Bearer `{{memberToken}}`
* **Body (`raw` -> `JSON`):**
  ```json
  {
    "query": "payment integration delays or overdue tasks",
    "limit": 10
  }
  ```
* **Optional Filters:** Include `"projectId": {{projectId}}` and/or `"sourceTypes": ["TASK", "MEETING", "DOCUMENT"]`.
* **Expected:** `200 OK` array sorted by `similarityScore` descending, with `sourceType`, `sourceId`, `title`, and `snippet`.

#### I3. Ask With RAG (Retrieval-Augmented Generation)
* **Method & URL:** `POST {{baseUrl}}/api/v1/workspaces/{{workspaceId}}/search/rag`
* **Auth:** Bearer `{{memberToken}}`
* **Body (`raw` -> `JSON`):**
  ```json
  {
    "question": "What decisions and blockers exist around auth or billing?",
    "topK": 8
  }
  ```
* **Expected:** `200 OK` with `provider` (`local-rag` or `gemini-rag`), `embeddingModel`, `answer` (with `[TYPE #ID]` citations), `sources`, and `suggestedNextSteps`.

#### I4. Verify Live Sync & MySQL Persistence
1. Create a new task, meeting, or document via Postman or the UI.
2. Immediately run **I2 Semantic Search** with keywords from that new item — it appears without needing a manual reindex because `KnowledgeSyncEventListener` updates `knowledge_vectors` after commit.
3. Verify in MySQL:
```sql
SELECT id, workspace_id, project_id, source_type, source_id, title, embedding_model, updated_at
FROM knowledge_vectors
ORDER BY updated_at DESC;
```
