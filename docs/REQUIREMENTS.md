# Product requirements

LostLink helps individuals and collection desks return property without publicly disclosing evidence of ownership. See [the detailed product brief](PRODUCT_BRIEF.md) for feature lists, stack and phase scope. The following describes planned behavior unless identified as live.

## Acceptance by scope

| Scope | Observable outcome |
|---|---|
| Foundation, phases 0–1 | A fresh Docker setup serves a responsive preview, real service probes and OpenAPI. V1 enables both search extensions. The migration survives restart. |
| MVP, phases 2–6 | Two verified users publish complementary reports with photos. Either can discover a plausible match. The owner can submit evidence. A reviewer approves at most one claim. A valid handover code records one return. Both can see their permitted history. |
| Collaboration, phases 7–8 | Participants can message and receive alerts. Approved organizations manage desks and inventory within their memberships. Platform admins review disputes and audit activity. |
| Advanced, phases 9–11 | A private route corridor broadens discovery. Compare supervised ranking to the baseline, benchmark retrieval and document measured results, deployment and demo. |

## Constraints

* Correctness takes precedence over availability for handover. A retry cannot issue a second recovery. Keep report edits versioned and out-of-date embedding results isolated.
* Use CPU inference on a 16 GB Windows laptop. Boot without models, paid services or optional infrastructure. Use explicit timeouts, bounded pools and paginated results. Measure latency and memory before promising service targets.
* Keep evidence private. Enforce actor, role and organization scope in retrieval and recheck before delivery. Revoke sessions on suspension. Exclude secrets from logs, events and caches.
* Support keyboard navigation, visible focus, responsive screens, status text independent of color, and recovery from service failure. Keep browser traffic same-origin.
* Test with real PostgreSQL, measured failure recovery, labeled data split by physical item, and versioned inputs. Targets such as 10,000 reports and 100 competing attempts are experiments pending implementation.

## Proposed metrics

Within an authorized scope and UTC creation cohort, count distinct published reports by type. Recovery rate is recovered lost reports divided by published lost reports, undefined for empty cohorts. Average recovery time uses only recovered lost reports, from publication to confirmed handover. Track confirmed pairs separately from suggestions. Count failed jobs once by job ID after retry exhaustion.
