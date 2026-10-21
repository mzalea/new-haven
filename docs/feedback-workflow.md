# Feedback players can follow

Refs #297 and #229. This first delivery adds the personal in-game inbox, replies,
append-only history, and trusted lifecycle updates. An unattended investigator
on a separate host is a later phase. No AI runtime, paid host, automatic issue
closure, or production automation is installed by this feature.

## Player experience

- `/feedback` explains submission and the GitHub audience; `/feedback <message>`
  saves a receipt before GitHub confirms an issue. Overlength messages are rejected,
  never silently shortened. Click the receipt to inspect it; do not resubmit just
  because GitHub is unavailable. Receipt references remain aliases after issue creation.
- `/feedback status` lists your reports, including local submissions awaiting
  creation. Questions come first, then unread changes, then other reports ordered
  by update time. `/feedback list <page>` shows five reports per page.
- `/feedback status <reference>` accepts an issue number, `#number`, or an `R-`
  receipt reference. It shows the original message, status, concrete update,
  next action, dates, pending replies and three recent history entries. Dates are UTC.
- `/feedback history <reference> [page]` shows five updates per page, newest first.
  Only displayed updates are marked read. A notification/list alone marks nothing read.
- `/feedback reply <reference> <message>` saves an answer to an issued report.
  Replies are published to that issue's reviewers, with player attribution, and
  appear as pending until publication is confirmed. Keep private information out
  of feedback and replies. A reply to an outstanding question resumes investigation;
  it cannot approve implementation or close an issue.
- Personal lookup and replies require UUID ownership, even for operators. The
  separate `/feedback admin list [page]` is permission-level-2 inspection of all
  report titles/statuses. It does not grant authority to reply as another player.

GitHub is an optional link, not required to understand the report. Related issues
appear in history without removing either reporter's original submission. Reports
closed/deferred by a maintainer stay in personal history with the recorded reason.

Notifications are coalesced into one summary when multiple updates wait, with at
most one notice per player per thirty seconds. Missed console delivery does not
lose the inbox/history. A console write is not proof the player saw the notice.
Status snapshots refresh every five seconds; after thirty seconds without fresh
sidecar data, the last valid information is shown as stale. Intentionally absent
tracking, loading, and transient failures never produce a false claim that a player
has no reports. Local outbox replay happens off-tick in bounded reads.

## Accepted state machine

```text
RECEIVED -> INVESTIGATING -> PLANNING -> AWAITING REVIEW
INVESTIGATING -> NEEDS INFORMATION -> INVESTIGATING (when an answer arrives)
INVESTIGATING / PLANNING -> DISPOSITION REVIEW

AWAITING REVIEW -- human approval --> APPROVED -> IN DEVELOPMENT
AWAITING REVIEW -- human revision --> INVESTIGATING
AWAITING REVIEW -- consider disposition --> DISPOSITION REVIEW
DISPOSITION REVIEW -- human decision --> DEFERRED / CLOSED / ARCHIVED
DISPOSITION REVIEW -- more evidence --> INVESTIGATING
DEFERRED / CLOSED / ARCHIVED -- human resumption --> INVESTIGATING
IN DEVELOPMENT -- exact beta proof --> IN BETA TESTING
IN BETA TESTING -- separate production decision and proof --> AVAILABLE ON LIVE
```

Both review states leave issues open. Negative recommendations read **Waiting for
maintainer review**, never **Not planned**. Human decisions require a reason. The
legacy `not_planned` state is retained for existing reports and explicit maintainer
review decisions. Silence never authorizes a transition. Lifecycle updates do not
close, delete, archive or otherwise mutate GitHub issues.

The allowed worker interface stops at investigation/planning/recommendation; it
cannot submit an approval, deferral, closure or deployment milestone. The operator
CLI is a trusted OS-account interface, not an Internet/player endpoint. The
`operator` string is audit attribution, not authentication. Do not give a future
worker the operator account or its filesystem/credentials. Arbitrary GitHub labels,
comments, issue text, and player replies are never approval or deployment evidence.

## Implementation and compatibility

SQLite migrations are additive. Existing issue mappings, outbox offsets, original
text, player identities and delivery queues remain. Old reports receive one
explicitly marked imported history entry; missing earlier history is not invented.
History entries identify player, worker, operator or legacy origin. The ledger
stores read marks for individual history sequences, not a blanket last-viewed time.

The bot writes `feedback-status.json` v1 for existing Core and
`feedback-status-v2.json` v2 beside it for the new inbox. New Core can show earlier
v1 information while v2 is unavailable. Projection files contain UUID ownership
and private report text: keep them on the existing private shared data volume;
never publish them through BlueMap, pack hosting, or an HTTP endpoint.

Submission/reply identities persist through retries. Ambiguous successful GitHub
POSTs must reconcile using stable report/comment markers before any repeat POST.
An absent marker after an ambiguous response is an operator investigation, not
permission to post again. Explicit HTTP rejections can retry; pending operations
and history remain. New submissions and new replies have independent admission
windows (production uses the existing configured per-hour limit); accepted retries
consume no further allowance. A rate-limited operation is visibly not filed/published.

The single existing FIFO consumer retains a failed ambiguous operation and later
lines until reconciliation; status publication and existing queued notifications
continue independently. Local receipts/replies remain visible during that delay.
Resolve the original remote outcome; do not reset offsets or erase creation state.
Replies to receipts without a confirmed issue number ask the player to wait.

## Beta acceptance and rollback

Deploy bot support before the new Core commands, preserve old v1 projection output,
and use normal PR checks / exact artifact beta handoff and client join. This is a
mixed Core/bot change; do not use a data-only reload. The feature advances the
client pack version; reconcile that bump with other concurrent features.

Before production signoff, a genuine beta player should:

1. Submit, copy the receipt, and see the pending state before issue confirmation.
2. Disconnect; record a trusted finding/question; reconnect and open the update.
3. Reply, see pending publication, then see the published answer and resumed investigation.
4. Use a second player to confirm foreign references disclose no content; check
   operators' default lists remain personal and explicit admin listing is privileged.
5. Exercise paging, recent versus earlier unread history, a renamed player,
   overlength input, and a duplicate-linked report.
6. Interrupt sidecar/GitHub access and restart the isolated server: retain local
   receipts and last valid snapshots; recover without duplicate issues/comments.
7. Verify a proposal says waiting for review, and a merged PR does not become live.

Automated fixtures and headless command GameTests do not replace the above visual,
real-consumer beta acceptance. Production promotion remains a separate decision.
Rollback uses previous bot/Core artifacts and preserved SQLite data; additive
new tables are left in place. Do not reset the database or replay ambiguous POSTs.
