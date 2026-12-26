# Product brief

Original requirements, sections 3 through 21. See PROJECT_STATUS.md for actual delivery.

```text
3. PROJECT OVERVIEW
============================================================

LostLink is an intelligent lost and found platform designed to
help individuals and organizations recover lost belongings.

Users can register lost or found items by providing:

- Item name
- Category
- Subcategory
- Description
- Colour
- Brand
- Model
- Multiple photographs
- Approximate location
- Approximate date and time
- Relevant identifying characteristics
- Private ownership verification information

The system automatically compares lost and found reports using
multiple AI/ML and algorithmic techniques.

Matching parameters include:

- Image similarity
- Text similarity
- Location proximity
- Time compatibility
- Category compatibility
- Brand similarity
- Colour similarity
- Structured attribute matching

The platform generates ranked potential matches, notifies
relevant users, enables secure communication, supports ownership
verification and manages the complete recovery lifecycle.

The platform should work for:

- Individual users
- Colleges
- Universities
- Hostels
- Corporate offices
- Shopping malls
- Airports
- Railway stations
- Metro stations
- Residential societies

The system should support cross-organization matching while
respecting permissions and user privacy.

MAIN DIFFERENTIATORS:

1. Multimodal AI matching.
2. Intelligent geographical matching.
3. Location and travel-route based searching.
4. Secure ownership verification.
5. Concurrent claim management.
6. Automated recovery workflow.
7. Chain-of-custody tracking.
8. Asynchronous AI processing.
9. Learning from confirmed and rejected matches.
10. Organization-level lost property management.

The application must be a complete working product.

Do not build a simple CRUD application with a chatbot attached.

============================================================
4. FINAL TECHNOLOGY STACK
============================================================

BACKEND:

- Java 21
- Spring Boot 3.x
- Maven
- Maven Wrapper
- Spring Web MVC
- Spring Data JPA
- Hibernate
- Spring Security
- JWT Authentication
- Bean Validation
- Spring AMQP
- Spring Cache
- Spring Scheduler
- Spring WebSocket
- STOMP
- Spring Boot Actuator
- Flyway
- OpenAPI / Swagger
- MapStruct where beneficial
- Lombok only where appropriate

FRONTEND:

- React
- Vite
- TypeScript
- Tailwind CSS
- Shadcn UI
- React Router
- TanStack Query
- React Hook Form
- Zod
- Axios
- Lucide React
- Recharts
- Leaflet
- OpenStreetMap-compatible map tiles
- Framer Motion for subtle animations

DATABASE:

- PostgreSQL 16
- pgvector
- PostGIS
- Flyway migrations
- Relational indexes
- Spatial indexes
- Vector indexes

AI AND MACHINE LEARNING:

- Python 3.11
- FastAPI
- Pydantic
- PyTorch
- OpenCLIP
- Sentence Transformers
- Scikit-learn
- NumPy
- Pandas
- Pillow
- OpenCV where appropriate
- XGBoost where justified
- Pytest

INFRASTRUCTURE:

- Docker
- Docker Compose
- Redis
- RabbitMQ
- MinIO
- Nginx
- Mailpit
- Prometheus
- Grafana
- GitHub Actions

TESTING:

- JUnit 5
- Mockito
- MockMvc
- Testcontainers
- Pytest
- Vitest
- React Testing Library
- Playwright
- Apache JMeter

RabbitMQ is the selected message broker.

Do not introduce Apache Kafka.

Do not introduce another database, frontend framework,
backend framework or infrastructure component unless there
is a genuine technical requirement.

============================================================
5. ARCHITECTURE REQUIREMENTS
============================================================

Use a modular monolith architecture for the Java backend.

Use a separate Python AI/ML service.

Avoid unnecessary microservices.

The architecture should contain:

1. React frontend
2. Nginx reverse proxy
3. Spring Boot backend
4. Python FastAPI ML service
5. Python background ML worker
6. PostgreSQL with pgvector and PostGIS
7. Redis
8. RabbitMQ
9. MinIO
10. Optional monitoring infrastructure

The Java backend should own the business logic and primary
application database.

The ML component should own AI inference and training logic.

Prefer a clear message contract between the Java backend
and Python worker.

Avoid allowing multiple services to independently modify
the same business tables without a documented ownership model.

Use package-by-feature architecture.

Suggested project structure:

LostLink/
    backend/
    frontend/
    ml-service/
    infrastructure/
        postgres/
        nginx/
        rabbitmq/
        monitoring/
    docs/
        decisions/
        diagrams/
        interview/
    scripts/
    tests/
        performance/
        e2e/
    .github/
        workflows/
    docker-compose.yml
    docker-compose.dev.yml
    .env.example
    .gitignore
    README.md
    AGENTS.md
    PROJECT_STATUS.md
    CHANGELOG.md

Backend base package:

com.lostlink

Suggested backend modules:

com.lostlink.auth
com.lostlink.user
com.lostlink.organization
com.lostlink.item
com.lostlink.category
com.lostlink.location
com.lostlink.media
com.lostlink.matching
com.lostlink.claim
com.lostlink.verification
com.lostlink.recovery
com.lostlink.custody
com.lostlink.notification
com.lostlink.chat
com.lostlink.analytics
com.lostlink.admin
com.lostlink.audit
com.lostlink.messaging
com.lostlink.config
com.lostlink.security
com.lostlink.exception
com.lostlink.common

Inside each module, create the necessary:

- Controllers
- Services
- Repositories
- Entities
- Request DTOs
- Response DTOs
- Mappers
- Validators
- Exceptions
- Events
- Event handlers

Do not create empty packages and unnecessary placeholder classes
for functionality that has not yet been implemented.

Follow:

- SOLID principles
- DRY principles
- KISS principles
- Separation of concerns
- Constructor dependency injection
- Encapsulation
- Clean transaction boundaries
- Appropriate interfaces
- Consistent naming conventions
- Centralized exception handling
- Structured logging
- Resource-level authorization

Use design patterns only when appropriate.

Potential design patterns:

- Strategy for matching algorithms
- State for item and claim lifecycle
- Factory for creating processing handlers
- Observer for domain events
- Repository for persistence
- Builder for complex objects

Avoid:

- God classes
- Circular dependencies
- Business logic inside controllers
- Returning JPA entities directly
- Unnecessary abstraction layers
- Excessively complex inheritance
- Hardcoded credentials
- Fake AI responses
- Duplicate business logic
- Catching exceptions without handling them
- Premature microservice architecture

============================================================
6. DOCKERIZATION FROM DAY ONE
============================================================

Dockerization is mandatory from Phase 1.

The entire application must be runnable using Docker Compose.

Create and maintain:

- backend/Dockerfile
- backend/.dockerignore
- frontend/Dockerfile
- frontend/.dockerignore
- ml-service/Dockerfile
- ml-service/.dockerignore
- infrastructure/postgres/Dockerfile if required
- infrastructure/nginx/nginx.conf
- docker-compose.yml
- docker-compose.dev.yml where useful
- .env.example

Use:

- Multi-stage Docker builds where appropriate
- Non-root application containers where practical
- Lightweight compatible base images
- Docker layer caching
- Persistent named volumes
- Health checks
- Dependency readiness checks
- Environment-based configuration
- Restart policies where appropriate
- Internal Docker networking
- Configurable host ports
- Resource-efficient container configuration

All application services should communicate using Docker service
names rather than hardcoded localhost addresses.

Browser requests should use the public frontend or reverse proxy
address.

Ensure persistent storage for:

- PostgreSQL
- MinIO
- RabbitMQ
- Redis where persistence is required
- Downloaded ML models
- Grafana configuration

Do not require locally installed Java, Python or Node.js to run
the fully containerized application.

Do not use Docker latest tags for important services without
documenting the decision.

Provide the following commands:

Start the core application:

docker compose up -d --build

Start all implemented application services:

docker compose --profile full up -d --build

Start optional monitoring:

docker compose --profile monitoring up -d

View container status:

docker compose ps

View logs:

docker compose logs -f

Stop the project:

docker compose down

Do not require docker compose down -v during normal development.

Never remove existing data volumes without explicit permission.

Use Docker Compose profiles for optional or heavyweight services.

The core application should include all infrastructure required
for currently implemented essential functionality.

Ensure optional profiles do not break service dependencies.

Suggested service ports:

Frontend / Nginx: 3000
Spring Boot backend: 8080
FastAPI: 8000
PostgreSQL: 5432
Redis: 6379
RabbitMQ AMQP: 5672
RabbitMQ management: 15672
MinIO API: 9000
MinIO console: 9001
Mailpit SMTP: 1025
Mailpit UI: 8025
Prometheus: 9090
Grafana: 3001

Make ports configurable through environment variables.

Expose development-only infrastructure ports on localhost
when external access is unnecessary.

Document port conflict resolution.

The application should support:

1. Fully Dockerized execution.
2. Hybrid development where infrastructure runs in Docker
   and application services run locally.

Prefer fully Dockerized execution as the default.

============================================================
7. AUTHENTICATION AND AUTHORIZATION
============================================================

Implement the following roles:

- USER
- ORGANIZATION_ADMIN
- PLATFORM_ADMIN

Authentication features:

- User registration
- Login
- Logout
- Email verification
- Resend verification email
- Forgot password
- Password reset
- Change password
- Access token generation
- Refresh token rotation
- Refresh token revocation
- Current authenticated user endpoint
- Profile management
- Account activation and suspension

Security implementation:

- BCrypt password hashing
- Short-lived JWT access tokens
- Secure refresh-token storage
- HttpOnly cookies where appropriate
- Secure cookie configuration for deployment
- Appropriate CSRF protection
- Explicit CORS allowlist
- Environment-based secrets
- Rate limiting
- Request validation
- Role-based authorization
- Resource ownership verification

Never allow public registration to assign administrative roles.

Do not expose passwords, internal tokens, verification answers
or unnecessary personal information in API responses.

Use Mailpit for local development email testing.

============================================================
8. CORE BUSINESS MODULES
============================================================

MODULE 1: USER MANAGEMENT

- Register and authenticate users.
- View user profile.
- Update profile.
- Upload profile photograph.
- Manage notification preferences.
- View personal lost and found reports.
- View submitted ownership claims.
- View recovery history.
- Manage account privacy.
- Delete or deactivate account where appropriate.

MODULE 2: LOST ITEM REPORTING

Support:

- Create lost item report.
- Upload multiple photographs.
- Enter item title.
- Enter item description.
- Select category.
- Select subcategory.
- Select colour.
- Specify brand and model.
- Enter additional attributes.
- Select approximate lost location.
- Select approximate lost date and time.
- Add private identifying information.
- Edit report.
- Withdraw report.
- Close report.
- View recommended matches.

Categories should include:

- Mobile phones
- Laptops
- Electronics
- Wallets
- Bags
- Keys
- Documents
- ID cards
- Jewellery
- Watches
- Earphones
- Clothing
- Books
- Accessories
- Personal belongings
- Other

MODULE 3: FOUND ITEM REPORTING

Support:

- Create found item report.
- Upload photographs.
- Select approximate found location.
- Select date and time.
- Provide public description.
- Provide hidden identifying characteristics.
- Keep ownership verification answers private.
- Transfer an item to an organization collection desk.
- View recommended lost reports.
- Review incoming claims.

Use a maintainable shared report model for lost and found items
where appropriate.

Avoid duplicating nearly identical entities and services.

MODULE 4: SEARCH AND DISCOVERY

Implement:

- Keyword search
- Semantic search
- Image-based search
- Category filtering
- Brand filtering
- Colour filtering
- Date range filtering
- Distance filtering
- Organization filtering
- Sorting
- Pagination
- Recently reported items
- Similar items
- Interactive map view

Support radius-based search:

- 1 km
- 5 km
- 10 km
- Custom configurable distance

Advanced feature:

Allow users to specify an approximate travel route when they
are uncertain where an item was lost.

Use PostGIS to locate potential matching reports within
a configurable corridor around that route.

Keep user travel history private and optional.

MODULE 5: ORGANIZATION MANAGEMENT

Implement:

- Organization registration
- Organization approval
- Organization membership
- Organization administrator dashboard
- Organization-specific inventory
- Multiple collection desks
- Organization-level analytics
- Organization report management
- Membership permissions
- Privacy-controlled cross-organization matching

Ensure organization-level access isolation.

MODULE 6: CLAIM MANAGEMENT

Implement:

- Submit ownership claim.
- Provide identifying details.
- Answer private verification questions.
- Upload proof of ownership.
- Review claim.
- Approve claim.
- Reject claim.
- Withdraw claim.
- Dispute claim.
- View claim status.
- Maintain claim history.

IMPORTANT CONCURRENCY REQUIREMENT:

Multiple users may simultaneously submit claims for the same item.

Only one valid claim may enter the approved or active handover
state for a found item at a time.

Use:

- Spring transactions
- Appropriate database locking
- Optimistic locking where appropriate
- Database constraints
- Partial unique indexes where suitable
- Conditional updates
- Idempotency

Do not rely on a simple check-then-save operation.

Prove correctness with concurrent integration tests.

MODULE 7: OWNERSHIP VERIFICATION

Implement:

- Hidden identifying attributes
- Private verification questions
- Optional purchase receipts
- Private evidence uploads
- Manual claim review
- Secure OTP-based handover
- OTP expiration
- Limited attempts
- OTP resend restrictions
- Single-use confirmation
- Verification history

Use a cryptographically secure random number generator for OTPs.

Do not store plaintext OTPs unnecessarily.

Do not reveal private verification answers in public responses.

An AI match score must never automatically approve ownership.

MODULE 8: RECOVERY AND CHAIN OF CUSTODY

Implement a proper lifecycle.

Suggested report states:

- DRAFT
- PROCESSING
- ACTIVE
- UNDER_REVIEW
- CLAIM_APPROVED
- AWAITING_HANDOVER
- RECOVERED
- CLOSED
- WITHDRAWN
- EXPIRED

Suggested claim states:

- SUBMITTED
- UNDER_REVIEW
- APPROVED
- REJECTED
- WITHDRAWN
- DISPUTED
- COMPLETED

Review and simplify these state models where necessary.

Keep background processing status separate from the report's
business lifecycle when appropriate.

Implement valid state transitions.

Prevent invalid state changes.

Track custody events:

- Item found
- Item submitted
- Item received by organization
- Item transferred
- Item stored
- Item collected
- Item returned to owner

Maintain an append-only custody event history.

Record the responsible actor, timestamp and relevant details.

MODULE 9: REAL-TIME CHAT

Implement:

- Private conversations
- WebSocket communication
- STOMP messaging
- Message history
- Unread message count
- Read receipts
- Participant authorization
- User blocking
- Report inappropriate conversations

Ensure only authorized conversation participants can access
messages or subscribe to private destinations.

MODULE 10: NOTIFICATIONS

Support:

- Potential match detected
- New ownership claim
- Claim approved
- Claim rejected
- Claim under review
- New message
- Handover code generated
- Recovery completed
- Report expiration reminders

Notification channels:

- In-app notifications
- WebSocket notifications
- Email notifications

Use asynchronous processing for external delivery where suitable.

MODULE 11: ADMIN AND ANALYTICS

Implement:

- User management
- Organization management
- Report moderation
- Claim dispute management
- Suspicious activity review
- Category management
- Audit logs
- Failed processing jobs
- Background task statistics
- Recovery analytics
- Matching performance metrics

Dashboard metrics:

- Total users
- Total lost reports
- Total found reports
- Active reports
- Recovered items
- Pending claims
- Recovery rate
- Average recovery time
- Category distribution
- Monthly report trends
- Confirmed AI matches
- Failed processing tasks

Define all analytics calculations precisely.

Never use fabricated dashboard statistics.

============================================================
9. AI/ML MATCHING ENGINE
============================================================

This is the core differentiating functionality.

Build a genuine multimodal AI matching engine.

Do not depend on paid AI APIs.

Do not use random numbers as predictions.

Do not hardcode matching results.

------------------------------------------------------------
9.1 IMAGE EMBEDDINGS
------------------------------------------------------------

Use a lightweight pretrained CLIP-compatible model.

Suggested starting model:

OpenCLIP ViT-B-32 with compatible pretrained weights.

Verify model compatibility, licensing and resource requirements.

Support:

- Multiple item photographs
- Image validation
- Image preprocessing
- Image resizing
- Image embedding extraction
- Embedding normalization
- CPU inference
- Optional GPU inference
- Model caching
- Model version tracking
- Corrupted image handling
- Embedding regeneration

Load models once per inference process.

Avoid loading a separate heavy model for every request.

Persist ML model downloads in a Docker volume.

Store image embeddings using pgvector.

Support multiple image comparison and document the
aggregation strategy.

------------------------------------------------------------
9.2 TEXT EMBEDDINGS
------------------------------------------------------------

Suggested starting model:

sentence-transformers/all-MiniLM-L6-v2

Generate embeddings from:

- Item title
- Public description
- Category
- Colour
- Brand
- Model
- Relevant public characteristics

Do not include sensitive ownership information.

Normalize embeddings.

Store text embeddings separately from image embeddings.

Verify actual vector dimensions before creating vector columns.

Never directly compare vectors from incompatible embedding spaces.

Record model identifiers and versions.

------------------------------------------------------------
9.3 LOCATION MATCHING
------------------------------------------------------------

Use PostgreSQL PostGIS.

Implement:

- Geographical coordinates
- Radius-based searching
- Spatial indexing
- Distance calculation
- Configurable proximity scoring
- Nearby report retrieval
- Optional route matching

Use appropriate geography types for distances in metres.

Preserve coordinate ordering correctly.

Protect exact locations from unauthorized users.

------------------------------------------------------------
9.4 TIME MATCHING
------------------------------------------------------------

Consider:

- Date of loss
- Date of discovery
- Approximate time
- Time difference
- Uncertain reporting dates
- Time zone handling

Avoid unnecessarily excluding plausible matches because
of inaccurate user-provided timestamps.

------------------------------------------------------------
9.5 STRUCTURED ATTRIBUTE MATCHING
------------------------------------------------------------

Compare:

- Category
- Subcategory
- Brand
- Colour
- Model
- Public physical attributes

Support missing values.

Use appropriate normalization and attribute-level comparisons.

Avoid treating missing data as definite disagreement.

------------------------------------------------------------
9.6 MULTIMODAL MATCHING ALGORITHM
------------------------------------------------------------

Implement an initial configurable weighted ranking algorithm.

Initial experimental weights:

Image similarity         40%
Text similarity          25%
Location proximity       15%
Attribute similarity     10%
Time compatibility       10%

Formula:

Score =
    0.40 * ImageSimilarity
  + 0.25 * TextSimilarity
  + 0.15 * LocationSimilarity
  + 0.10 * AttributeSimilarity
  + 0.10 * TimeSimilarity

These are experimental starting weights.

Do not claim they are optimal without evaluation.

Requirements:

- Normalize component scores to compatible scales.
- Handle missing images.
- Handle missing descriptions.
- Handle missing locations.
- Handle missing attributes.
- Redistribute available weights when features are missing.
- Use configurable thresholds.
- Allow re-ranking.
- Prevent matching a report against itself.
- Compare compatible lost and found reports.
- Exclude closed or unavailable reports.
- Respect organization permissions and visibility settings.

Return:

- Overall matching score
- Image similarity score
- Text similarity score
- Location similarity score
- Attribute similarity score
- Time compatibility score
- Ranking position
- Human-readable match reasons

Display similarity scores as ranking information.

Never describe an uncalibrated similarity score as a
probability of actual ownership.

------------------------------------------------------------
9.7 EFFICIENT CANDIDATE GENERATION
------------------------------------------------------------

Avoid comparing every item against every existing report.

Use:

- Report-type filtering
- Active status filtering
- Attribute-based candidate selection
- Vector similarity retrieval
- Geographical candidate retrieval
- Candidate deduplication
- Combined candidate generation
- Multimodal reranking
- Configurable top-K results

Evaluate:

- Exact vector search
- HNSW indexes
- Appropriate spatial indexes
- Retrieval speed
- Retrieval recall
- Filtering trade-offs

Use approximate indexes when the dataset size and measured
performance justify them.

Explain the computational complexity and optimization strategy.

------------------------------------------------------------
9.8 TRADITIONAL MACHINE LEARNING
------------------------------------------------------------

I want a genuine supervised ML component in addition
to pretrained embedding models.

Collect feedback from:

- Confirmed matches
- Rejected matches
- Verified recoveries
- Manually labelled examples

Create a training dataset containing:

- Image similarity
- Text similarity
- Geographical distance
- Time difference
- Brand match
- Colour match
- Category match
- Attribute similarity
- Missing feature indicators
- Ground truth match label

Implement:

- Data preprocessing
- Feature engineering
- Dataset validation
- Logistic Regression baseline
- Random Forest comparison
- Optional XGBoost comparison
- Model evaluation
- Model serialization
- Model versioning

Use separate training, validation and testing datasets.

Prevent data leakage.

Photographs and reports belonging to the same physical object
must not be split across training and testing partitions.

Do not treat every unconfirmed recommendation as a negative label.

Handle class imbalance.

Evaluate:

- Precision
- Recall
- F1-score
- Confusion matrix
- Precision@K
- Recall@K
- Mean Reciprocal Rank
- Precision-recall curves where appropriate

Compare:

1. Text-only matching
2. Image-only matching
3. Weighted multimodal matching
4. Supervised ML ranking

Do not fabricate training data quality or evaluation results.

Clearly distinguish synthetic test data from real-world data.

Keep the weighted matching engine as a functional baseline
until sufficient labelled data is available.

Provide a reproducible dataset preparation guide.

============================================================
10. RABBITMQ AND ASYNCHRONOUS PROCESSING
============================================================

RabbitMQ is a mandatory part of this project.

The primary purpose is to prevent computationally expensive
AI processing from blocking user-facing APIs.

Example workflow:

1. User uploads a lost or found item.
2. Backend validates the request.
3. Images are stored in MinIO.
4. Report metadata is saved in PostgreSQL.
5. A processing event is persisted.
6. API returns a successful submission response.
7. An outbox publisher publishes the processing event.
8. RabbitMQ delivers the event to a Python ML worker.
9. ML worker generates image and text embeddings.
10. ML worker publishes embedding results.
11. Spring Boot consumes the results.
12. Matching engine retrieves and ranks candidates.
13. Match results are persisted.
14. Relevant notifications are queued.
15. Users receive notifications.

Suggested queues:

- item.processing.queue
- embedding.results.queue
- matching.queue
- notification.queue
- email.queue
- Appropriate retry queues
- Appropriate dead-letter queues

Review and simplify queue topology where appropriate.

Implement:

- Durable queues
- Persistent messages where needed
- Explicit exchanges
- Routing keys
- Manual acknowledgements
- Publisher confirms
- Bounded retries
- Exponential backoff
- Dead-letter queues
- Prefetch configuration
- Idempotent consumers
- Correlation IDs
- Message schema versioning
- Job status tracking
- Transactional outbox pattern

Use a clear message payload containing appropriate fields:

- eventId
- eventType
- schemaVersion
- correlationId
- reportId
- reportVersion
- createdAt
- payload

Avoid transmitting large image binaries through RabbitMQ.

Pass secure object references and required metadata.

Prevent duplicate database writes when an event is redelivered.

Ensure stale AI results cannot overwrite newer report revisions.

Test:

- Worker restart
- RabbitMQ restart
- Duplicate message delivery
- Failed ML inference
- Invalid message payload
- Retry exhaustion
- Temporary storage unavailability
- Stale event handling

Document:

- Why RabbitMQ was selected
- Why Kafka was not required
- Difference between producer and consumer
- Exchanges and queues
- Acknowledgement mechanism
- Publisher confirms
- Dead-letter queues
- At-least-once delivery
- Idempotency
- Transactional outbox

============================================================
11. REDIS CACHING
============================================================

Use Redis for genuine performance requirements.

Potential use cases:

- Frequently accessed category data
- Appropriate public search results
- Rate limiting
- Short-lived verification state
- Selected dashboard aggregates
- Temporary processing metadata

Implement:

- Cache-aside pattern where appropriate
- Configurable TTL
- Cache invalidation
- Safe cache key design
- Graceful cache failure handling
- Cache hit and miss metrics

Never expose one user's private data through another user's cache.

PostgreSQL must remain the authoritative source for:

- Ownership
- Claim approval
- Item lifecycle
- Recovery status
- Custody history

Do not introduce caching without defining the invalidation
strategy and measuring the benefit.

============================================================
12. DATABASE DESIGN
============================================================

Design a normalized relational database.

Potential tables:

- users
- roles
- user_roles
- refresh_tokens
- email_verification_tokens
- password_reset_tokens
- organizations
- organization_members
- collection_desks
- categories
- item_reports
- item_images
- item_attributes
- item_private_details
- text_embeddings
- image_embeddings
- match_results
- match_feedback
- claims
- claim_evidence
- claim_status_history
- verification_challenges
- handover_codes
- custody_events
- recoveries
- conversations
- conversation_participants
- messages
- notifications
- notification_preferences
- processing_jobs
- outbox_events
- processed_events
- audit_logs

These are suggested tables.

Review, normalize and consolidate the schema appropriately.

Do not create tables that serve no implemented business purpose.

Use:

- Primary keys
- UUID identifiers where appropriate
- Foreign keys
- Unique constraints
- Check constraints
- Composite indexes
- Partial unique indexes
- Spatial indexes
- Vector indexes
- UTC timestamps
- Created and updated timestamps
- Optimistic locking version columns
- Appropriate deletion policies

Use Flyway for every schema change.

Set Hibernate ddl-auto to validate.

Do not use automatic schema updates.

Do not modify previously applied migrations.

Create new migrations for subsequent changes.

Ensure PostgreSQL supports:

CREATE EXTENSION IF NOT EXISTS vector;

CREATE EXTENSION IF NOT EXISTS postgis;

Create a reproducible custom PostgreSQL Docker image containing
both extensions when required.

Verify them using real SQL queries.

Provide:

- ER diagram
- Table descriptions
- Relationships
- Cardinality
- Indexing strategy
- Important constraints
- Query optimization strategy
- Data retention strategy

Avoid N+1 query problems.

Use EXPLAIN ANALYZE for important safe benchmark queries.

============================================================
13. FRONTEND DESIGN REQUIREMENTS
============================================================

The frontend must look like a polished commercial SaaS product.

Avoid generic college project dashboards.

Design direction:

- Modern
- Premium
- Trustworthy
- Minimal
- Clean
- Professional
- Responsive
- Accessible

Suggested visual identity:

- Brand name: LostLink
- Primary colour: Deep blue or indigo
- Accent colour: Teal
- Neutral background
- Clean typography
- Consistent spacing
- Subtle shadows
- Rounded cards
- Professional icons
- Clear visual hierarchy
- Smooth but minimal interactions

Use an original LostLink logo or simple original vector mark.

Avoid:

- Excessive gradients
- Random floating decorations
- Excessive animations
- Large unnecessary empty spaces
- Generic placeholder text
- Excessive use of emojis
- Non-functional buttons
- Fake statistics
- Hardcoded API responses
- Repetitive card layouts

Required pages:

01. Landing page
02. Login
03. Registration
04. Email verification
05. Forgot password
06. Reset password
07. User dashboard
08. Report lost item
09. Report found item
10. Explore items
11. Map-based search
12. Item details
13. AI match results
14. Side-by-side comparison
15. My reports
16. My claims
17. Claim submission
18. Ownership verification
19. Handover verification
20. Messages
21. Notifications
22. Recovery history
23. User profile
24. Settings
25. Organization dashboard
26. Admin dashboard
27. Analytics dashboard

LANDING PAGE:

Include:

- Professional navigation
- Clear project identity
- Strong problem statement
- Report Lost Item action
- Report Found Item action
- Search functionality
- How it works section
- Recent public reports when available
- Privacy and security information
- Responsive footer

USER DASHBOARD:

Include:

- Personal overview
- Active lost reports
- Active found reports
- Potential AI matches
- Pending claims
- Recovered items
- Recent activity
- Quick actions

AI MATCHING PAGE:

Make this one of the best-designed pages in the application.

Display:

- Lost item photographs
- Found item photographs
- Side-by-side comparison
- Overall matching score
- Image similarity
- Text similarity
- Location proximity
- Time compatibility
- Matching attributes
- Missing information
- Human-readable match reasons
- Submit ownership claim action
- Contact action where authorized

MAP PAGE:

Include:

- Interactive map
- Approximate item markers
- Marker clustering where useful
- Category filtering
- Radius-based search
- Item preview cards
- Privacy-preserving locations

ALL PAGES:

Implement:

- Loading skeletons
- Responsive layouts
- Form validation
- Meaningful error states
- Empty states
- Toast notifications
- Confirmation dialogs
- Keyboard accessibility
- Appropriate colour contrast
- Consistent navigation
- Mobile navigation
- Pagination
- Light and dark modes when practical

Every implemented button must perform its intended function.

Never invent success metrics, user counts or recovery statistics.

Use clearly separated development-only seed data.

============================================================
14. REST API DESIGN
============================================================

Use versioned API routes:

/api/v1/

Suggested endpoint groups:

/api/v1/auth
/api/v1/users
/api/v1/organizations
/api/v1/categories
/api/v1/items
/api/v1/media
/api/v1/search
/api/v1/matches
/api/v1/claims
/api/v1/verification
/api/v1/recoveries
/api/v1/custody
/api/v1/conversations
/api/v1/notifications
/api/v1/analytics
/api/v1/admin

Follow REST conventions.

Implement:

- Correct HTTP methods
- Appropriate status codes
- Request DTOs
- Response DTOs
- Bean validation
- Centralized exception handling
- Consistent error format
- Pagination
- Filtering
- Sorting
- Idempotency where appropriate
- OpenAPI documentation
- Correlation IDs

Use asynchronous submission responses where applicable.

Avoid returning internal stack traces.

Document request and response examples.

Maintain Swagger UI and an importable API collection.

============================================================
15. SECURITY AND PRIVACY
============================================================

LostLink handles photographs, personal information, locations
and private ownership evidence.

Implement secure handling of this data.

Requirements:

- Environment-based secrets
- Password hashing
- Short-lived authorization tokens
- Secure refresh-token management
- Role-based access control
- Resource-level authorization
- Organization-level data isolation
- Input validation
- File upload size limits
- Image content validation
- Safe generated object names
- Private MinIO buckets
- Short-lived authorized signed URLs
- Image metadata removal where appropriate
- Sensitive log redaction
- Login rate limiting
- OTP attempt limits
- Secure error responses
- Audit logging
- Data retention policies
- Account deletion handling

Never expose publicly:

- Exact home addresses
- Personal phone numbers by default
- Private email addresses
- Private verification questions and answers
- Ownership evidence
- Raw OTP values
- Passwords
- Authentication secrets
- Exact private locations
- Sensitive document information

For identity documents and similar sensitive belongings,
avoid publicly displaying identifiable document photographs.

Do not implement facial recognition.

Do not identify people from uploaded images.

AI matching should focus on physical belongings.

Perform authorization checks on the backend even when the
frontend hides restricted actions.

============================================================
16. LOGGING AND MONITORING
============================================================

Implement:

- Structured application logs
- Appropriate logging levels
- Request correlation IDs
- Background job tracking
- Error logging
- Audit logs
- Spring Boot Actuator
- Micrometer
- Prometheus
- Grafana

Track meaningful metrics:

- API request count
- API latency
- HTTP error rate
- Database connection usage
- JVM memory usage
- Cache hit rate
- RabbitMQ queue depth
- Processing job failures
- ML inference latency
- Matching throughput
- Recovery count

Monitor only metrics actually supported by the implementation.

Provide Grafana dashboards during the monitoring phase.

Avoid exposing sensitive actuator endpoints publicly.

============================================================
17. TESTING REQUIREMENTS
============================================================

Testing must be implemented progressively throughout development.

BACKEND TESTING:

- Unit tests
- Service tests
- Repository integration tests
- Controller tests
- Authentication tests
- Authorization tests
- Validation tests
- Transaction rollback tests
- Concurrent claim tests
- Message idempotency tests
- Cache invalidation tests
- File upload validation tests
- State transition tests

Use:

- JUnit 5
- Mockito
- MockMvc
- Testcontainers

Use real PostgreSQL integration tests with required extensions.

Do not substitute H2 for PostgreSQL-specific behaviour.

ML TESTING:

- Image embedding generation
- Text embedding generation
- Vector dimension validation
- Similarity calculation
- Missing feature handling
- Weight normalization
- Ranking correctness
- Corrupted image handling
- Model version handling
- Evaluation metrics
- Data leakage checks

FRONTEND TESTING:

- Authentication flows
- Form validation
- API integration
- Report submission
- Search filters
- Match display
- Claim submission
- Responsive rendering
- Authorization-aware navigation

END-TO-END TESTING:

Create a reproducible demonstration:

1. User A registers.
2. User B registers.
3. User A reports a lost item.
4. User B reports a corresponding found item.
5. Background processing begins.
6. Real AI embeddings are generated.
7. The matching engine identifies a potential match.
8. The matching explanation is available.
9. User A receives a notification.
10. User A submits an ownership claim.
11. User B reviews the claim.
12. The claim is approved.
13. Handover verification is completed.
14. The item is marked as recovered.
15. A competing claim cannot be approved.
16. Recovery and custody history are updated.

PERFORMANCE TESTING:

Create reproducible performance tests for:

- Report creation
- Large report datasets
- Keyword search
- Vector search
- Radius-based search
- Concurrent claims
- Cache performance
- Asynchronous processing throughput
- Database query optimization

Suggested experimental targets:

- 10,000 synthetic reports
- 100 concurrent claim attempts
- 500 labelled item photographs when available
- Compare indexed and unindexed search
- Compare cached and uncached API responses
- Compare text-only and multimodal matching

These are experimental targets.

Do not report them as achieved unless they have been measured.

Publish actual test results in documentation.

Include machine specifications and test conditions.

============================================================
18. CI/CD AND DEPLOYMENT
============================================================

Create GitHub Actions workflows for:

- Backend build
- Backend tests
- Frontend build
- Frontend linting
- Frontend tests
- Python tests
- Docker image build validation

Use appropriate caching for dependencies.

Do not commit secrets.

Do not automatically deploy to paid cloud infrastructure.

Do not publish Docker images or push code externally
without explicit authorization.

Provide documentation for:

- Local Docker deployment
- Local development
- Environment variables
- Database migrations
- ML model setup
- Backup and restore
- Container troubleshooting
- Production deployment considerations

Ensure the project can be cloned and started with minimal setup.

============================================================
19. DOCUMENTATION REQUIREMENTS
============================================================

Create and maintain the following:

README.md
AGENTS.md
PROJECT_STATUS.md
CHANGELOG.md

docs/PROJECT_OVERVIEW.md
docs/REQUIREMENTS.md
docs/ARCHITECTURE.md
docs/HIGH_LEVEL_DESIGN.md
docs/LOW_LEVEL_DESIGN.md
docs/DATABASE_DESIGN.md
docs/API_REFERENCE.md
docs/AI_MATCHING_ENGINE.md
docs/ML_TRAINING.md
docs/RABBITMQ.md
docs/REDIS.md
docs/SECURITY.md
docs/TESTING.md
docs/PERFORMANCE.md
docs/DOCKER_SETUP.md
docs/DEPLOYMENT.md
docs/TROUBLESHOOTING.md
docs/INTERVIEW_PREPARATION.md
docs/DEVELOPMENT_ROADMAP.md

Create documentation progressively as functionality is implemented.

Do not fill files with unnecessary placeholder content.

Create Mermaid diagrams for:

- High-level architecture
- Low-level architecture
- Database ER diagram
- Authentication flow
- Report submission
- Image processing
- Multimodal matching
- RabbitMQ message flow
- Claim approval
- Concurrent claim handling
- Recovery workflow
- Chain of custody
- Docker deployment

Create architecture decision records for important decisions.

Examples:

- Why Java Spring Boot?
- Why modular monolith?
- Why a separate Python ML service?
- Why PostgreSQL?
- Why PostgreSQL instead of MongoDB?
- Why pgvector?
- Why PostGIS?
- Why RabbitMQ instead of Kafka?
- Why Redis?
- Why MinIO?
- Why Flyway?
- Why optimistic or pessimistic locking?
- Why transactional outbox?
- How are duplicate messages handled?
- How is matching accuracy evaluated?

============================================================
20. INTERVIEW PREPARATION AND MENTORSHIP
============================================================

You must also act as my technical mentor.

I want to understand this project, not simply possess
AI-generated source code.

After every phase, update:

docs/INTERVIEW_PREPARATION.md

Include:

1. What functionality was implemented.
2. Why it was implemented.
3. What real-world problem it solves.
4. How it works internally.
5. Important Java concepts.
6. Important Spring Boot concepts.
7. Important database concepts.
8. Relevant data structures and algorithms.
9. Relevant operating system concepts.
10. Relevant computer network concepts.
11. Machine learning concepts.
12. Low-level design decisions.
13. High-level design decisions.
14. Alternatives considered.
15. Engineering trade-offs.
16. Possible failure scenarios.
17. How failures are handled.
18. Time and space complexity where relevant.
19. Common technical interview questions.
20. Model interview answers.

For important features, provide:

- Simple Hinglish explanation
- Simple English explanation
- Technical English explanation
- Relevant source file references
- Request-to-response execution flow
- A practical example
- Potential interviewer follow-up questions

Explain concepts using actual implemented code.

Avoid generic textbook answers disconnected from this project.

At the end of each phase, provide a short learning exercise
that I can perform to verify my understanding.

============================================================
21. DEVELOPMENT PHASES
============================================================

Implement the project incrementally.

PHASE 0: PLANNING AND SYSTEM DESIGN

- Inspect development environment.
- Finalize functional requirements.
- Finalize non-functional requirements.
- Define MVP and advanced features.
- Create high-level design.
- Create low-level design.
- Create ER diagram.
- Design important database constraints.
- Define REST API contracts.
- Define lifecycle state transitions.
- Create architecture diagrams.
- Define development roadmap.
- Document architecture decisions.
- Create persistent AGENTS.md instructions.

PHASE 1: FULLY DOCKERIZED PROJECT INITIALIZATION

- Initialize Git if necessary.
- Create repository structure.
- Initialize Java Spring Boot backend.
- Configure Maven Wrapper.
- Initialize React TypeScript frontend.
- Initialize Python FastAPI service.
- Configure PostgreSQL 16.
- Configure pgvector and PostGIS.
- Configure Flyway.
- Configure Swagger.
- Configure health endpoints.
- Create Dockerfiles for all application services.
- Configure Docker Compose.
- Configure Nginx.
- Create environment templates.
- Create persistent Docker volumes.
- Create initial smoke tests.
- Create professional frontend application shell.
- Display actual backend and ML service connectivity.
- Verify that all essential containers start.
- Verify database persistence.
- Verify application connectivity.

PHASE 2: AUTHENTICATION AND USER MANAGEMENT

- Database migrations
- User entities
- Roles
- Registration
- Login
- JWT
- Refresh-token rotation
- Email verification
- Password reset
- Authorization
- User profiles
- Mailpit integration
- Authentication frontend
- Security tests

PHASE 3: LOST AND FOUND ITEM MANAGEMENT

- Categories
- Lost item reports
- Found item reports
- Multiple image uploads
- MinIO integration
- Private identifying information
- Location selection
- PostGIS integration
- Search and filtering
- Map view
- User dashboard
- My reports
- Integration tests

PHASE 4: AI/ML MATCHING ENGINE

- ML model setup
- Image embeddings
- Text embeddings
- pgvector integration
- Location scoring
- Attribute scoring
- Temporal scoring
- Candidate selection
- Weighted ranking
- Matching explanations
- Match result persistence
- Side-by-side comparison UI
- Real AI integration tests

PHASE 5: RABBITMQ AND BACKGROUND PROCESSING

- RabbitMQ Docker service
- Exchanges
- Queues
- Routing keys
- Python ML worker
- Embedding result consumers
- Transactional outbox
- Retry policies
- Dead-letter queues
- Idempotency
- Background job monitoring
- Failure recovery tests

PHASE 6: CLAIMS AND RECOVERY

- Ownership claims
- Evidence upload
- Private verification
- Concurrent claim protection
- Claim approval and rejection
- Handover OTP
- Recovery lifecycle
- Chain-of-custody events
- Recovery history
- Concurrency tests
- Transaction tests

PHASE 7: CHAT AND NOTIFICATIONS

- WebSockets
- STOMP
- Private messaging
- Notification center
- Email notifications
- RabbitMQ notification workers
- Notification preferences
- Conversation permissions

PHASE 8: ORGANIZATIONS AND ADMINISTRATION

- Organization registration
- Membership management
- Organization permissions
- Collection desks
- Cross-organization matching
- Platform admin dashboard
- Organization dashboard
- Report moderation
- Analytics
- Audit logs

PHASE 9: PERFORMANCE OPTIMIZATION AND ADVANCED ML

- Redis caching
- Database indexing
- Query optimization
- Vector index optimization
- Spatial query optimization
- Advanced route matching
- ML dataset preparation
- Feedback collection
- Supervised ranking model
- Model evaluation
- Matching benchmark comparisons

PHASE 10: TESTING, DEVOPS AND MONITORING

- Comprehensive automated testing
- End-to-end testing
- Security review
- JMeter performance testing
- Docker optimization
- CI/CD
- GitHub Actions
- Prometheus
- Grafana
- Responsive UI review
- Accessibility review
- Deployment documentation
- Troubleshooting documentation

PHASE 11: PORTFOLIO AND INTERVIEW PREPARATION

- Professional GitHub README
- Architecture diagrams
- Database diagrams
- Application screenshots
- Demo guide
- Actual performance benchmarks
- Actual ML evaluation results
- Resume-ready project description
- ATS-friendly resume bullet points
- One-minute project explanation
- Two-minute technical explanation
- Detailed technical walkthrough
- Java interview questions
- Spring Boot interview questions
- DBMS interview questions
- System design interview questions
- Machine learning interview questions
- Docker and RabbitMQ interview questions
- Project-specific cross-questions
- Challenges faced and actual solutions

Resume descriptions must only claim functionality that has
actually been implemented.
```
