# Phase 7 · Real-time chat and notifications

**Complete for local development, 25 December 2026.** All eight services are healthy. The existing Spring application hosts the STOMP endpoint and a separate RabbitMQ notification listener. No external deployment, Git commit or Phase 8 implementation.

**English.** Only the finder and claimant can use a claim conversation. Messages and alerts persist across reconnects. Members choose which routine updates reach their email.

**Hinglish.** Har claim ke finder aur claimant ki private conversation hai. Message database mein save hota hai, phir socket se update milta hai. Email ka choice user ke paas hai.

## Acceptance checklist

| Requirement | Status and evidence |
|---|---|
| WebSocket and STOMP | Passed. The browser connected through Nginx, subscribed to an authorized room, sent a STOMP draft and received an update. A third authenticated member's subscription was denied. |
| Conversation privacy and permissions | Passed. An outsider received 404 on history. PostgreSQL integration tests covered suspended peers and read-only closed claims. Both directions of a block prevent sending. Prior history remains available. |
| History, unread count and receipts | Passed. The browser observed one unread message, live replies and a Read receipt. Java checked the exclusive cursor, deduplication and a receipt that leaves newer messages unread. |
| Blocking and reporting | Passed. A blocked send returned 403. Unblocking restored access. Test report reasons persisted for future moderation. |
| Notifications and preferences | Passed. The center displayed claim, message and expiry events. Mark all read cleared alerts. The opt-in produced one local private-message email, and the subsequent opt-out suppressed further mail. Delivery records also covered matches, review, approval, rejection, code requests and recovery. |
| Worker resilience and reminders | Passed. Rollback tests used PostgreSQL with simulated SMTP failures and a mock AMQP channel to verify retries, terminal rejection and duplicate suppression. The live browser test used RabbitMQ and Mailpit. A separate SQL test advanced the deadline and verified closure and job cancellation. |
| Build and regression | Passed. Maven 25, Vitest 7, Playwright 7. TypeScript, Vite, backend and frontend Docker builds passed. Mobile layout inspected at 390 px. Python code was unchanged. |
| Migration and restart | Passed. Flyway V7 succeeded. Counts before and after PostgreSQL restart were seven messages, 51 alerts and two private conversation flags. Zero active test reports remained. The notification queue had one consumer, no backlog and zero dead letters. Four earlier Phase 5 processing test dead letters remain separate. |
| Unverified | Multi-node routing, production SMTP, real user moderation, prolonged outages, high-volume socket limits and a live crash exactly after SMTP acceptance. |

## Implementation inventory

* Added backend/src/main/java/com/lostlink/auth/SocketConfig.java, chat/ChatService.java, chat/ChatController.java, chat/ChatUpdates.java, notification/NotificationController.java and notification/NotificationWorker.java. Updated auth/SecurityConfig.java and matching/MatchStore.java. Added ChatIT and NotificationIT.
* Added backend/src/main/resources/db/migration/V7__chat_and_notifications.sql. New tables are chat_messages, chat_blocks, conversation_reports, notification_preferences and notifications. Added opt-in item expiry and a claim history notification trigger. V1–V6 are unchanged.
* Added frontend/src/reports/Communication.tsx and communication.css. Updated Workspace.tsx, Claims.tsx, Details.tsx, session.ts, AccountRoutes.tsx, vite.config.ts and e2e/reports.spec.ts. Changed backend/pom.xml for Spring Boot's WebSocket starter and frontend/package.json and package-lock.json for @stomp/stompjs 7.2.1.
* Updated infrastructure/nginx/nginx.conf and scripts/smoke.ps1. Added scripts/build-local.ps1. No new service, exposed port or secret. The new durable notification queues use the current RabbitMQ volume.
* Added [communication guide](CHAT_AND_NOTIFICATIONS.md), [decision 008](decisions/008-communication.md) and this report. Updated README, AGENTS, PROJECT_STATUS, CHANGELOG and the architecture, schema, API, security, broker, Docker, test, roadmap and interview guides.

[API contracts](API_REFERENCE.md) cover /api/v1/conversations, message history and writes, read receipts, blocking, reports, /api/v1/notifications, counts, read actions, preferences and /api/v1/items/{id}/expiry. STOMP uses /ws, /user/queue/inbox, /user/queue/chat/{claimId} and /app/chat/{claimId}. The [sequence diagram](CHAT_AND_NOTIFICATIONS.md) traces delivery.

## Reproduce in PowerShell

Start from the project root with Docker Desktop running. Docker twice rejected a OneDrive reparse point during build context transfer. A plain-file staging script solved it. The commands below rebuild the two affected services using existing infrastructure images. For a first installation see [full image setup](DOCKER_SETUP.md). The local script uses a fresh temporary folder for build inputs, with the original .env supplied separately.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/setup.ps1
docker compose config -q
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/build-local.ps1
docker compose up -d --no-build --wait
docker compose ps
Invoke-RestMethod http://localhost:8000/health
```

Wait for two ready models before the regression suite. Use Java 21, Node and Edge. Tests leave fictional accounts, messages, alerts, claims and archived reports. The smoke check briefly interrupts the local project database.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/identity-tests.ps1
Push-Location frontend
npm.cmd ci
npm.cmd test
npm.cmd run build
$env:BROWSER_CHANNEL='msedge'
npx.cmd playwright test --workers=1
Pop-Location
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/smoke.ps1 -RestartDatabase
docker compose exec -T rabbit rabbitmqctl list_queues name messages_ready messages_unacknowledged consumers
```

[Messages](http://localhost:3000/messages) · [Notifications](http://localhost:3000/notifications) · [Swagger](http://localhost:3000/swagger-ui/index.html) · [Spring](http://localhost:8080/actuator/health) · [FastAPI](http://localhost:8000/health) · [Mailpit](http://localhost:8025) · [RabbitMQ](http://localhost:15672) · PostgreSQL 55432 · MinIO 9000/9001 · SMTP 1025 · AMQP 5672.

Use two verified fictional accounts in separate browser profiles. Submit a claim, open its private conversation and send a message while the recipient views Notifications. Check unread indicators, read receipts and the category preference in Mailpit. Block and unblock the other member. See [manual steps](CHAT_AND_NOTIFICATIONS.md).

## Decisions and limits

One conversation per claim keeps participant identity tied to existing ownership records. REST handles durable browser writes, and STOMP signals trigger authorized refreshes. Notification delivery is asynchronous. Existing account and handover codes still use their separate mandatory email flows. Automatic closure requires an explicit owner choice. A single Spring instance handles socket routing. SMTP acceptance and a database update cannot be atomic, so an interruption can cause duplicate mail. Mailpit is shared and intended for fictional data. Reporting records a flag. Administrator review is pending.

The first browser check revealed a preference checkbox reverting while its request was pending. The final UI preserves the pending value and tests the committed setting. Mobile navigation now uses two rows. See [eight interview questions, answers and exercise](INTERVIEW_PREPARATION.md).

**Recommended next phase** is Phase 8, organization registration, collection desks, scoped permissions and administration.
