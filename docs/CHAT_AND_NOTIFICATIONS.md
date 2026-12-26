# Private messages and notifications

## Using the feature

Sign in with two separate fictional accounts. Publish a found report and submit a claim as the other member. Open **Claims → Open private conversation** or [Messages](http://localhost:3000/messages). Each claim has its own conversation. Check the recipient's unread badge, then open the thread to see the sender's Read receipt. Use Block user to stop both directions across claims, Unblock user to undo your own block, or Report conversation to record a reason privately. Completed, withdrawn and rejected claims retain read-only history.

Open [Notifications](http://localhost:3000/notifications) for account activity. A notification opens its relevant claim, report, comparison or message thread. Mark all read affects the notification list only. Opening the actual conversation advances its message receipts. Email preferences cover matches, claims and returns, messages and expiry. Match preferences also use the existing profile setting. Account security and handover codes remain mandatory. New-message email is off by default. Use [Mailpit](http://localhost:8025) only with fictional accounts.

Open your own active report and expand **Automatic closure**. Choosing a period replaces the existing schedule. Off is the default. The scheduler sends one reminder per deadline during the final day and closes a still-active report once due. Open claims are then rejected by V6. A reserved item is protected until it becomes active again. Turn off cancels future expiration while active.

## Request flow

```mermaid
sequenceDiagram
  participant A as Claimant
  participant J as Spring
  participant P as PostgreSQL
  participant Q as RabbitMQ
  participant B as Finder
  B->>J: STOMP CONNECT with current bearer
  B->>J: Subscribe to own inbox and claim destination
  J->>P: Check account, active family, claim and blocks
  A->>J: POST message with client UUID
  J->>P: Lock claim and pair, store message and alert
  P-->>J: Commit
  J-->>B: Private STOMP change signal
  B->>J: Fetch authorized history and acknowledge through visible ID
  J-->>A: Receipt change signal
  J->>Q: Confirmed persistent notification ID
  Q->>J: Manual-ack delivery
  J->>P: Recheck account, preferences and read state
  J-->>B: Notification refresh signal
  opt Eligible for email
    J->>J: Send generic mail via local SMTP
  end
  J->>P: Persist outcome before acknowledgement
```

The browser uses HTTP for a request receipt, WebSocket/STOMP for changes and HTTP for authoritative reads. A STOMP SEND command is also available for client integrations. Messages contain plain text. Private channel signals carry only CHAT, CHANGED or NOTICE. After reconnect the client reloads current data. Polling supplements push delivery. The thread loads 40 lines at a time. Notifications load 30 at a time. A timestamp on each line records when the other member marked it read. A visible, open thread marks through the newest loaded ID. This is an application receipt, with no claim that someone read every word.

## Authorization and consistency

Spring accepts the transport upgrade on /ws with configured origins. Authentication happens in SocketConfig on CONNECT. The browser sends its access token in the STOMP Authorization header, never the URL. Spring checks signature and issuer through the existing decoder, expiry, account and refresh family. The only subscriptions are /user/queue/inbox and /user/queue/chat/{claimId}. The latter also requires participation without an active block or suspension of the peer. Direct broker destinations and arbitrary subscription patterns are denied. The server rechecks live sessions at outbound delivery. Only refresh hints travel on private server channels. REST history always requires participation. Members keep prior history when blocked.

The two participants are the claimant and the found report owner. Those IDs already exist in the claim relationship. ChatService locks the claim and takes a transaction-scoped lock derived from the sorted member IDs, serializing sends against blocks even on another claim. A sender and client UUID identify a message. Duplicate identical writes in an open room return the prior ID. Changing text or thread under that ID returns conflict. The 30-message-per-minute check is a local abuse guard and can race across different peers. Reports are recorded once per participant and claim. Admin review belongs to Phase 8.

## Delivery and limits

Committed notifications serve as both inbox and outbox. MatchStore inserts one recommendation per member and report pair at or above the display threshold. Refreshing the pair does not spam either owner. Claim history triggers enqueue alerts for submission, review, approval, rejection, dispute, withdrawal, code request and recovery. The code request alert contains no digits. The original collection email remains a separate mandatory operation. A message and its notification share a transaction.

NotificationWorker leases up to 16 entries per tick, publishes the notice ID to RabbitMQ, and consumes with a single Spring listener. The listener reads current preferences and skips suspended accounts, disabled categories and messages already read or blocked. Mail contains a category and a link, without chat text, verification details or proof. The stored status reflects SMTP acceptance or a skipped email. After four sender errors the inbox item remains and delivery is dead-lettered. A crash between SMTP acceptance and the status update can duplicate email. Operators should inspect delivery state before replaying anything.

The simple STOMP broker and user registry are local to one application instance. A clustered deployment would need shared routing, multiple-consumer deduplication and transport encryption. Production retention, moderation review and abuse controls remain open. See [broker operations](RABBITMQ.md), [API](API_REFERENCE.md) and [verification](TESTING.md).
