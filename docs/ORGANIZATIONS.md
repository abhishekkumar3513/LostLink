# Organizations, collection desks and administration

## Local walkthrough

1. Register and verify separate fictional accounts for the operator, team lead, staff and finder. Use [Mailpit](http://localhost:8025). This shared local inbox is unsuitable for real identities.
2. Only the database operator should grant platform access. In a local development copy, verify the intended account and replace the example email below with its exact address. This is a manual operator command. It was not applied to the running project. Sign in again after a grant.
3. The lead opens [Organizations](http://localhost:3000/organizations) and requests approval. The independent operator opens [Platform admin](http://localhost:3000/admin), verifies the applicant UUID under Users and approves under Organizations.
4. As lead, add two named locations, invite a verified email, and ask that person to accept from My teams. Staff can receive or release items. Only team admins can manage memberships, add desks and change consent. Admins cannot remove or demote themselves.
5. As finder, open an active found report and choose a desk. Request transfer and physically bring it there. Staff confirm receipt, then release to the finder for a verified return. The finder handles claim decisions and code verification. Lost report owners may link a report for tracking without a custody event. Filter Explore by organization under advanced filters.
6. Try a second team, revoke membership, then reload the former member's direct dashboard URL. Expect 404. Check Audit as platform admin. Use a fictional reason when closing an active report or resolving a dispute. Review a conversation flag without opening its messages. Use the reported UUID to identify the account under Users.

```powershell
docker compose exec -T postgres psql -U postgres -d lostlink -c "INSERT INTO user_roles(user_id,role) SELECT id,'PLATFORM_ADMIN' FROM users WHERE email='operator@example.test' AND verified AND NOT suspended ON CONFLICT DO NOTHING"
```

## REST reference

Use the authenticated same-origin client under /api/v1. The acting user comes from the bearer subject. Successful writes return 204 except registration, which returns a UUID. List pages start at zero with 20 rows for inventory and queues. Public search retains its existing page size.

| Method and path | Body or result |
|---|---|
| GET /organizations | Current memberships and invitations plus published desks of approved teams |
| POST /organizations | name, creates a pending application |
| GET /organizations/{org}?page=0 | Accepted members only, reports, metrics, sharing and roster |
| POST /organizations/{org}/desks | name, including public location |
| POST /organizations/{org}/members | email of verified staff candidate |
| PATCH /organizations/{org}/members/{member} | action ACCEPT or DECLINE for invitee, REMOVE, PROMOTE or DEMOTE for admins |
| PATCH /organizations/{org}/sharing | enabled boolean |
| POST /organizations/{org}/reports/{report} | desk UUID and version, active report owner only |
| PATCH /organizations/{org}/reports/{report} | version and step RECEIVE, RELEASE or DECLINE for team, CANCEL for owner before receipt or while linked |
| GET /search?organization={org} | Filter public reports or own reports by approved organization |
| GET /admin/overview | Metrics, categories, months and job counts |
| GET /admin/queues/{queue}?page=0 | ORGANIZATIONS, REPORTS, USERS, DISPUTES, FLAGS, FAILURES or AUDIT |
| PATCH /admin/organizations/{id} | decision APPROVE, REJECT, SUSPEND or RESTORE |
| PATCH /admin/users/{id}/suspension | suspended boolean, revokes sessions when enabled |
| POST /admin/categories | name, additive catalog to preserve existing references |
| POST /admin/reports/{id}/close | version and reason, closes active reports irreversibly |
| POST /admin/disputes/{id}?reopen=true | version and reason, false rejects, true returns to review |
| POST /admin/flags/{claim}/{reporter} | mark reported conversation reviewed |

A missing or unapproved workspace returns 404. Insufficient role returns 403. A stale movement, duplicate membership or invalid transition returns 409. Reload before retrying. Expiry checks skip pending and held items. An overdue expiry can run after release. The owner may cancel a pending request even if the organization is suspended. A team with received items cannot be suspended until they are released. Report closure is blocked while requested or held. Only active reports may be linked. Released reports retain their original desk association.

## Visibility and measurement

Membership transactions lock the organization first. Movement locks and checks the scoped report and version before changing custody. V4 invalidates old vectors and V5 schedules reprocessing on revision changes. Matching between different organizations requires two approved teams with sharing enabled. Within a team and for personal public reports, approval of any linked team suffices. Consent is checked during candidate retrieval, score storage and delivery. Enable sharing and refresh potential matches to score previously excluded pairs. Existing notifications only point to the recipient's own report. Public browsing and manual claims remain independent of recommendation consent. Membership gives no extra access to chat, answers, proof or codes.

Metrics are all-time and include fictional development data. Inventory metrics filter by the current report association. A recorded return belongs to the found report's scope, and linked lost reports count in their own scope.

* Users counts all accounts. Lost and found count reports by kind across all statuses. Active counts ACTIVE only. Held counts RECEIVED. Recovered counts recovered found reports. Linked counts recovered lost reports.
* Recovery rate is 100 times linked divided by lost, rounded to one decimal. Average hours uses confirmed time minus creation time for each linked lost report, rounded to two decimals. Empty denominators display a dash.
* Pending claims count SUBMITTED, UNDER_REVIEW, APPROVED and DISPUTED for scoped found reports. Confirmed matches count confirmed returns with a linked lost ID and a stored score at or above the recommendation threshold under permitted sharing at submission. Collection began in V8. This measures overlap with recommendations, without inferring causation or ranking accuracy.
* Categories count all reports per catalog name. Months show the latest 12 nonempty UTC creation months. Jobs count the latest processing generation per report by state. Failed tasks count current FAILED rows after retry exhaustion. Retry replaces the current generation. There is no historical failure rate.
* Audit rows record actor, action, target, optional team, decision detail and time. Admins should avoid entering private evidence in reasons. Chat flags show only submitted reasons and IDs. The user suspension action remains separate from marking a flag reviewed.
