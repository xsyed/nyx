# 07 · Serve exact periods and choices

D2 · First live read · Django

## Goal

Expose complete read-only snapshots and owned choices.

## Description

Implement the GET routes, consistent read, ISO date validation, catalog, period bounds and JSON error contract. Keep service paths relative to Django’s prefix.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Missing period returns the exact key without creating data. UTC disagreement does not shift the selected period.
- [ ] Verify scope and owner isolation throughout nested references, stale IDs and unauthenticated JSON responses.
- [ ] Exercise prefixed routes through staging nginx. Measure query growth, payload and time for small and large months.

## Verification

- Django test `test_mobile_snapshot_is_complete_and_private`

## Dependencies

- [Authorize and disconnect a phone](04-phone-grants.md)
- [Resolve budget dates, goals and duplicates](06-budget-goal-data.md)
