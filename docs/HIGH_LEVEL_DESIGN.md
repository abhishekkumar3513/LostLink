# Target system

```mermaid
flowchart LR
  Web[React and Leaflet] --> Proxy[Nginx]
  Proxy --> API[Java modular monolith]
  API --> DB[(PostgreSQL + PostGIS + pgvector)]
  API --> Objects[Private MinIO]
  API --> ML[FastAPI]
  API --> Cache[Redis]
  API -->|outbox relay| Broker[RabbitMQ]
  Broker --> Worker[Python worker]
  Worker -->|scoped image read| Objects
  Worker -->|embedding result| Broker
  Broker -->|result and notification consumers| API
  API --> Mail[Mailpit]
  API -->|STOMP| Proxy
  Metrics[Prometheus] --> API
  Grafana --> Metrics
```

One Java deployment owns identity, inventory, search, claims, custody, communication and audit. Python owns model execution and training. It gets scoped object access and public features. Only Java writes business tables. A slow model should delay suggestions while ordinary reporting remains available.

## Planned report submission and image processing

```mermaid
sequenceDiagram
  participant U as Reporter
  participant J as Java
  participant S as MinIO
  participant P as Postgres
  participant Q as RabbitMQ
  participant W as Worker
  U->>J: Public fields and separate private proof
  J->>S: Validate, strip metadata, store private images
  J->>P: Commit report, media keys, job and outbox
  J-->>U: 201 with processing pending
  J->>Q: Publish event and await confirm
  Q->>W: Deliver event ID, revision and scoped image references
  W->>S: Fetch authorized images
  W->>W: Decode, resize, embed and normalize
  W->>Q: Confirm result publication before acknowledging input
  Q->>J: Versioned vectors
  J->>P: Deduplicate, check revision and persist
  J-->>Q: Acknowledge after commit
```

Reconcile orphaned uploads after failed commits. Use bounded retries with backoff, dead letters for invalid or exhausted work and controlled replay. Duplicate delivery is expected across a crash between commit and acknowledgment.

## Planned multimodal retrieval

```mermaid
flowchart LR
  A[Opposite active visible reports] --> V[Same-model vector neighbors]
  A --> G[Radius or optional route]
  A --> F[Category and attributes]
  V --> D[Union by report ID]
  G --> D
  F --> D
  D --> R[Recheck eligibility and rank]
  R --> K[Top K with component reasons]
  K --> H[Human review]
```

Start with image/text/location/attributes/time weights 40/25/15/10/10. Divide the weighted sum of available signals by their total weight. With no signals abstain. Compare normalized vectors within one model version, using the best valid photo pair initially. Measure the bias toward many photos. Preserve component scores and uncertainty. Use elapsed time with tolerance and geography in metres. Evaluate Recall@K and ranking quality against held-out objects before changing indexes or weights. A score is never a probability of ownership.
