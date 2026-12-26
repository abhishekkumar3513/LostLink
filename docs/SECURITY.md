# Account security

## Phase 10 · Defensive review

* Confirmed loopback publication of local development ports and the absence of a host mapping for RabbitMQ metrics. Verified unauthenticated denial at the Spring scrape endpoint and 403 for an ordinary member on metrics and actuator environment. A dedicated scrape key is separate from the worker and user credentials.
* Existing regression tests cover account suspension, refresh reuse, CSRF, restricted media, private evidence, organization isolation, claim races, restricted conversations and stale work. Nginx now omits URL paths from access logs. The request filter generates its own request ID. Avoid logging arbitrary exception payloads or enabling debug tracing against personal data.
* Checked the proxied request ID, frame denial, MIME sniffing protection and CSP. During verification the gateway and Spring both emitted two security headers. Nginx now hides those upstream copies and applies each once. Only hashed static assets receive long expiration. Gzip targets CSS and JavaScript.
* npm audit --omit=dev reported zero production advisories in this run. This is limited to npm's report at test time. No external security assessment or complete Java, Python or image dependency scan was performed.
* Remaining deployment work includes isolating the bootstrap database password, restricted object storage credentials, trusted HTTPS ingress, private monitoring, centralized secret rotation, multi-instance throttling, log retention and tested backups. Mailpit and the local Prometheus interface are for trusted fictional development data only.

## Phase 9

Only public category names enter Redis. Route search uses authenticated POST, rounded waypoints, bound geometry and no-store responses. The route form keeps stops in memory and clears them on exit. Never enable request-body tracing or export real member data without authorization. Keep the review JSON Lines files and model artifacts under ignored .local. Treat joblib as executable input.

## Phase 8

[Organization permissions](ORGANIZATIONS.md) use current database membership. The global ORGANIZATION_ADMIN label alone grants no team access. Only a live PLATFORM_ADMIN may reach admin routes. A flag supplies its reason and participant IDs for review. The moderator does not inherit chat or proof access.

## Phase 7 messaging

The HTTP upgrade route permits the WebSocket handshake. SocketConfig authenticates STOMP CONNECT with an in-memory bearer and checks current family, expiry and account status again for subscriptions and outbound data. Only exact per-user destinations are accepted. Claim room membership and blocks are checked on subscriptions and sends. Message text and report reasons stay out of notification emails and RabbitMQ. The client renders text as plain React content. Do not place passwords, codes or evidence in messages.

Chat history is retained for both participants after blocking or closing a claim. The report action stores a private moderation record. Administrative review, production retention policies and multi-instance socket routing remain future work. See [communication boundaries](CHAT_AND_NOTIFICATIONS.md).

## Claim privacy and collection codes

Only the submitting member and the found report's owner may read claim details or private proof. List responses omit answers. UUIDs do not grant access. Spring restricts actions by actor and phase, independent of ranking. Images use the same validation and re-encoding as report photos. A separate proof lookup rechecks participation. Proof IDs are never linked to searchable reports, ordinary media delivery or the worker.

The challenge is bound to a claim and nonce using a separate HANDOVER_SECRET. SecureRandom selects eight digits, including possible leading zeros. A constant-time digest comparison checks the string. The database clock enforces a ten-minute lifetime, five attempts per challenge and a cooldown of sixty seconds between issues with a maximum of three per hour per claim. A replay with a new request key cannot reuse a consumed challenge. The original key returns its prior receipt. No code is returned through the app or stored in clear text in PostgreSQL. The email itself contains the code. Protect the SMTP destination and keep Mailpit local to fictional testing.

The [OWASP OTP guidance](https://cheatsheetseries.owasp.org/cheatsheets/Multifactor_Authentication_Cheat_Sheet.html#one-time-passwords) informs expiry, single use and attempt limits. This collection code is a final exchange check after manual review. It does not independently prove ownership. Production requires secure mail, restricted storage, evidence retention policies, encryption and independent dispute escalation.

## Phase 5 worker boundary

A separate WORKER_SECRET protects GET /internal/jobs/{eventId} via a Spring Security access decision. User JWTs alone grant no access. Nginx does not proxy this route. The worker accepts a validated UUID and fixed internal service destinations. An event must be leased, current and visible. Input is marked no-store. Job metadata is returned only alongside an authorized owner's matches. Keep the broker and management port local, protect the credentials and restrict dead-letter access. Production needs separate least-privilege broker accounts and TLS.

## Match access

MatchService checks the bearer subject against an active report. Candidate visibility is checked at selection and delivery. PhotoStore verifies membership of the photo in the current report version. Only processed report photographs and allowlisted public text enter inference. Keep ownership clues out of public fields. Treat vectors as sensitive derived data. V4 invalidates them on edit or closure.

ML_SECRET is generated locally. Java supplies it to FastAPI via X-ML-Key on the private Compose network. No browser endpoint proxies /internal/embed. Local loopback still exposes the health service. Before deploying, restrict network access, protect internal traffic, rotate secrets and add per-account quotas to expensive refreshes.

## Report and image access

Reports require a verified active member. Only owners may edit, close, withdraw or read their private details. All active reports and attached item photos are visible to signed-in members unless the author is suspended. Profile photos are self-only. Closure blocks future reads by other users. It cannot erase a copy already downloaded. Use fictional data and keep names, receipts, addresses, serial numbers and IDs out of public fields and images.

PhotoStore verifies access on every request. MinIO denies anonymous reads. Nginx logs request paths without query strings. The browser may retain search parameters in history. Map tiles load from OpenStreetMap and reveal the viewed area to that provider. See [ADR 004](decisions/004-reports.md) for bounds, cleanup and privacy trade-offs.

## Implemented request flow

```mermaid
sequenceDiagram
  participant B as Browser
  participant J as Spring Security and IdentityService
  participant P as PostgreSQL
  participant M as Mailpit
  B->>J: GET csrf, then POST register with CSRF header
  J->>P: Insert user, USER role and verification digest
  J->>M: After commit, send email with fragment link
  B->>J: POST verify with single-use token
  J->>P: Lock owner, consume token and activate
  B->>J: POST login
  J->>P: Check password and persist refresh digest
  J-->>B: JWT in JSON and HttpOnly refresh cookie
  B->>J: GET users/me with bearer
  J->>P: Check active family, status and roles
  J-->>B: Profile projection
  B->>J: POST refresh with cookie and CSRF header
  J->>P: Lock account, consume token, insert successor
  alt Token already consumed
    J->>P: Revoke family and commit
    J-->>B: 401 and expired cookie
  else Rotation accepted
    J-->>B: New JWT and cookie
  end
```

* IdentityController validates records and returns projections. Public registration never accepts roles. IdentityService assigns USER explicitly. Suspension requires PLATFORM_ADMIN. ORGANIZATION_ADMIN has no global administrative rights. Organization-scoped grants await membership support. No default administrator is seeded.
* BCrypt uses cost 12. Registration, reset and change require 12 or more characters with a 72-byte ceiling. Login uses a dummy hash for missing accounts. Generic responses reduce account disclosure. Delivery timing can still differ for eligible addresses.
* JWT_SECRET is a random 32-byte key encoded in hex. Use the setup script. Spring verifies HS256 and issuer lostlink. Access tokens last ten minutes plus decoder clock tolerance. The JWT contains random identifiers and timestamps. Session status and roles come from SQL on protected requests.
* Refresh credentials are 32 random bytes, URL-safe encoded, stored only as SHA-256 digests in SQL. A family expires seven days after login regardless of rotation. Retain consumed digests until expiry to detect reuse. Logout revokes one family. Password changes, resets and suspension revoke all active families. Reactivation never revives a revoked session.
* Verification links last 24 hours and reset links 20 minutes. Requesting a replacement invalidates the earlier link. A fragment keeps the token out of HTTP URLs. The client removes it from the address bar, retains it in component state and sends it only on form submission. Reopen the original message if you reload the form. Mailpit has the raw links by design.
* The frontend fetches a masked CSRF token before writes. Spring validates the matching cookie for cookie-based requests. Bearer-only authorization uses an explicit header. Refresh cookies are HttpOnly, SameSite Strict and scoped to /api/v1/auth. Set COOKIE_SECURE=true and use HTTPS with WEB_ORIGIN before deployment. Local development allows localhost and 127.0.0.1 on WEB_PORT. For a hosted instance pass an explicit HTTPS-only ALLOWED_ORIGINS list to Spring and remove development origins.
* JWTs remain in memory. Web Locks serialize refresh in supporting browsers. After an expired access token, the client checks that the session still belongs to the same user before retrying an edit. Refresh reuse fails closed, which may require another login after a dropped response.
* AuthThrottle limits each direct peer and auth POST route to 12 attempts per minute, or 60 for refresh, in one JVM. Nginx users share the proxy peer. Do not trust arbitrary forwarding headers. Before wider deployment, introduce trusted ingress limits and distributed per-account controls.
* Local SMTP is best effort after commit. Logs omit addresses, credentials and token values on delivery errors. Request another link after SMTP recovery. Durable retries belong to the messaging phase. Run with fictional addresses and test-only passwords. Use separate migration credentials at deployment and prevent public access to Mailpit, Swagger and direct service ports.

See [the HTTP contracts](API_REFERENCE.md) and [ADR 003](decisions/003-sessions.md).
