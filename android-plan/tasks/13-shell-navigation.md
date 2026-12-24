# 13 · Finish the shared shell

D3 · Shared state, Balance and Activity · Loop

## Goal

Make tab switching, month control and Account predictable.

## Description

Apply the shared dark visual system, accessible dock, typography, motion settings and sheet navigation. Keep screen state local and consume the month model.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] From Balance open Account, dismiss, change month, visit Activity and Insights, and return with Back. Verify one shared month and no extra dock actions.
- [ ] Open Sign out with a fake session and verify all private state is cleared.
- [ ] Check the profile target leaves room for large negative amounts. Inspect the dock and controls against the Balance reference.

## Verification

- JVM test `backStackRetainsMonth`
- Instrumented journey `tabsAndProfileRespectNavigation`
- [Visual review guide](../../design/references/README.md) · [balance](../../design/references/balance.png)

## Dependencies

- [Coordinate month and refresh state](11-month-state.md)
- [Localize money without changing value](12-money-format.md)
