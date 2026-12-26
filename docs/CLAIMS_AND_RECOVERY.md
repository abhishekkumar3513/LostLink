# Claims, collection and return

Only another member can claim an active found report. A finder reviews the claimant's answers against the item and their own hidden notes. A similar photo is a lead. No ranking result authorizes handover.

## Try the workflow

1. Use separate browser profiles for two verified test members. Create a lost report and a similar found report. Choose fictional information and sanitized proof.
2. Open the lost report, choose View potential matches and select Claim this item. The comparison link preselects the matching lost report when it is in the recent list. You can also open a found report directly.
3. Enter identifying details and answer the private question about a hidden feature. Optionally upload one JPEG or PNG receipt or proof image. Check the selected lost report before submitting.
4. In the finder's profile open Claims, select the incoming claim and review proof. Compare it with private report notes. Start review, then approve or reject. An approved item leaves search. Other claims cannot reserve it.
5. The claimant checks [Mailpit](http://localhost:8025) for the latest handover message. Share the code in person at collection. The finder enters it and confirms return. Both users can view the completed claim in Claims → Recovery history. Refresh or wait for the page to poll.
6. To test a disagreement, dispute a rejection or approval as the claimant. A disputed approval keeps the reservation and freezes code verification. The finder can reopen review or reject. A claimant can withdraw before completion. See [organization and moderation permissions](ORGANIZATIONS.md) for staff boundaries. Private proof stays with the participants.

## State transitions

```mermaid
stateDiagram-v2
  [*] --> SUBMITTED
  SUBMITTED --> UNDER_REVIEW: Finder starts review
  UNDER_REVIEW --> APPROVED: Finder reserves active report
  SUBMITTED --> REJECTED
  UNDER_REVIEW --> REJECTED
  APPROVED --> REJECTED: Release
  APPROVED --> DISPUTED: Freeze
  REJECTED --> DISPUTED: Appeal
  DISPUTED --> UNDER_REVIEW: Release and review
  DISPUTED --> REJECTED: Resolve
  APPROVED --> COMPLETED: Code accepted
  COMPLETED --> [*]
```

Withdrawal is allowed from submission, review, approval or dispute. Closing or withdrawing an active found report rejects unresolved claims. On return, V6 rejects open rivals and adds a history entry for each. Business state and the Phase 5 job state remain independent. ACTIVE → RESERVED → RECOVERED invalidates matching and prevents edits to reserved items. Releasing a reservation restores ACTIVE and schedules fresh processing.

## Transaction boundaries

```mermaid
sequenceDiagram
  participant A as Finder
  participant S as ClaimService
  participant P as PostgreSQL
  participant M as Mailpit
  A->>S: APPROVE with version and request key
  S->>P: Lock request key, found report and claim
  S->>P: Check review state and reserve one claim
  S->>P: Store code digest, history and receipt
  P-->>S: Commit
  S->>M: Send code to verified claimant
  A->>S: HANDOVER with latest version and code
  S->>P: Lock and verify approved claim and live challenge
  alt Wrong code
    S->>P: Commit failed attempt and receipt
    S-->>A: 422
  else Correct code
    S->>P: Consume code, complete claim, recover reports and close rivals
    S->>P: Append RETURNED and persist unique recovery and receipt
    P-->>S: Commit
    S-->>A: 200 COMPLETED
  end
```

ClaimService.once uses a transaction-scoped advisory lock for the actor and request key. Repeating the same payload returns the original receipt. A changed payload on the same key returns 409. The server uses a keyed fingerprint, including proof bytes or the code, without storing the request body. A report row lock serializes different claims for one item. A claim row lock and expected version reject stale actions. The unique partial index independently enforces one reservation. A completed claim retains that reservation permanently.

A linked lost report is recovered only if it is still active, unchanged and owned by the claimant. A later edit leaves it untouched, while return of the found property still succeeds. This protects an unrelated replacement from accidental closure. Each recovery has a distinct ID. The winner and finder see the custody trail. A rival sees their own claim history only. The stored actor is a UUID, displayed as a role to avoid exposing identity.

## Operational limits

* Handover issues a random eight-digit code at approval. It uses an independent HANDOVER_SECRET, HMAC-SHA256, claim ID and random nonce. Ten-minute expiry, five failed attempts, a one-minute cooldown and three issues per rolling hour per claim apply. Only the claimant may request a replacement. A replacement invalidates the previous challenge. Verification requires the finder, a live approval and an active verified claimant.
* SMTP runs after commit. Delivery is best effort. Check the latest message and request a replacement if needed. The history records the request to send, with no guarantee of receipt. Anyone with local Mailpit access can read test mail. Use fictional accounts only. Phase 7 will address queued notifications.
* Proof uses the existing private MinIO bucket and image validation pipeline. Java checks participants at download. Claims are excluded from the generic media endpoint and matching inputs. Cleanup skips linked proof. Uncommitted uploads can remain until the existing orphan sweep. Do not include secrets, full ID numbers or payment information in images.
* Found and reported events reflect self-reported discovery time and server creation time. Reservation, release and return record the responsible actor and database time. The app role cannot change or delete history. Organization transfers and collection desks depend on Phase 8. No physical return is inferred from upload or approval alone.

See [schema](DATABASE_DESIGN.md), [API](API_REFERENCE.md), [tests](TESTING.md) and [decision](decisions/007-claims.md).
