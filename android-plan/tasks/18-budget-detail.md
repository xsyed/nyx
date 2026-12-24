# 18 · Inspect category budgets

D4 · Insights · Loop

## Goal

Show budget activity by actual date from either entry point.

## Description

Implement Balance budget row and Insights budget list. Resolve extra rows and preserve the originating month on drill-down.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Open from Balance and verify 1011 left, 66.3 percent used and Transport over by 40. Return to Balance.
- [ ] Open from Insights and inspect a January row assigned to December. Verify date and assignment labels and unchanged ledger.
- [ ] Compare no allocations, zero remaining, unspent limits and overage.

## Verification

- JVM test `budgetResolvesExternalEntries`
- Instrumented journey `budgetDrillDownUsesActualDate`
- [Visual review guide](../../design/references/README.md) · [balance](../../design/references/balance.png) · [budgets](../../design/references/budgets.png)

## Dependencies

- [Show Activity and recent entries](15-activity.md)
- [Explore category planets](16-insights-picker.md)
