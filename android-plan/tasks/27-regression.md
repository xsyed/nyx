# 27 · Replay the complete synthetic journey

D6 · Regression and private release · Loop

## Goal

Verify feature interactions under accessibility and lifecycle changes.

## Description

Add the final cross-feature regression using the shared fixture. Run all approved checks and compare screenshots. Report any missing or partial evidence.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Start at Balance, inspect Activity, edit, check Insights and budgets, change month, lock and return. Assert restored draft and owner boundaries.
- [ ] Verify large fonts, long amounts, high contrast, motion disabled, hidden animation pause and rapid month changes.
- [ ] Check named unit and device XML, screenshots and reviewer result. Record all residual visual differences.

## Verification

- JVM test `fullMonthRegressionMatchesFixture`
- Instrumented journey `pixelExpenseJourney`
- [Visual review guide](../../design/references/README.md) · [balance](../../design/references/balance.png) · [activity](../../design/references/activity.png) · [housing](../../design/references/housing.png)

## Dependencies

- [Confirm and recover deletion](26-confirm-delete.md)
