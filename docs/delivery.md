# How we ship

Develop on a task branch using [Local development](development.md), run the
relevant checks and open a PR. Shipping main runs build immutable artifacts,
install them on beta and record successful client compatibility evidence.
Production promotion selects that tested release; it does not rebuild it.
Docs-only runs perform checks without producing a release.

Start with [Delivery operations](delivery-operations.md) for the checklist.
[Selective delivery](release-skeleton.md) owns the classification and safety
contract; [Delivery decisions](delivery-decisions.md) explains its rationale.
[Delivery status](STATUS.md) records outcomes, not live health.
