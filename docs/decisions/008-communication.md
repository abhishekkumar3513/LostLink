# 008 · Claim-based conversations and durable notifications

Phase 7 reuses the claim ID and two existing participants. This removes a second membership list that could drift from ownership. It deliberately excludes arbitrary direct messages and group conversations.

Use Spring WebSocket/STOMP for per-user change signals. The browser retrieves authorized records through existing bearer-protected REST endpoints. This extra round trip avoids retaining sensitive text in the broker and recovers history after a disconnected tab reconnects. The optional STOMP send path uses the same message service.

Store notifications in the transaction that causes them. Use RabbitMQ for email delivery through the existing Java SMTP integration. A separate queue isolates email retries from ML jobs. A new container would duplicate configuration for a small local workload. Preserve the separate account and collection code flow. Only user-selected deadlines expire reports. See [workflow and limitations](../CHAT_AND_NOTIFICATIONS.md).
