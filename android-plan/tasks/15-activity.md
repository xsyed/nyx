# 15 · Show Activity and recent entries

D3 · Shared state, Balance and Activity · Loop

## Goal

Present a stable, scrollable Stream ledger with website duplicate review.

## Description

Build the date groups, direction styling, clipped Saturn, newest two Balance rows, unavailable and empty states. Use the fixed web route and a fake browser boundary.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Tap Recent, verify descending ID ties, long descriptions, actual dates, neutral direction and signed amounts. Scroll the final row above the dock.
- [ ] A positive duplicate count opens the expected website month without tokens. Return after simulated review and verify it disappears.
- [ ] Switch empty and failed loads. Verify only the confirmed empty state offers a first entry and retry reloads the failed state.

## Verification

- JVM test `activityGroupsByActualDate`
- Instrumented journey `recentToActivityAndReview`
- [Visual review guide](../../design/references/README.md) · [activity](../../design/references/activity.png) · [empty](../../design/references/empty.png) · [load-error](../../design/references/load-error.png)

## Dependencies

- [Finish the shared shell](13-shell-navigation.md)
