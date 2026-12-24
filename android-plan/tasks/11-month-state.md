# 11 · Coordinate month and refresh state

D3 · Shared state, Balance and Activity · Loop

## Goal

Keep a single consistent month across all tabs.

## Description

Implement the shared StateFlow with injected clock, repository and owner scope. Distinguish foreground, tab and explicit refresh events.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Test adjacent months, gaps, year rollover, changed local date and later recorded periods.
- [ ] Ignore stale replies after account or period changes. Preserve only the correct same-month snapshot with an offline notice.
- [ ] Tab changes reuse data. Foreground and pull refresh once while an open draft remains intact.

## Verification

- JVM test `latestOwnerAndPeriodWin`

## Dependencies

- [Verify sign-in through Balance](10-first-proof.md)
