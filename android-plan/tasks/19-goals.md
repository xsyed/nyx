# 19 · Display existing goals

D4 · Insights · Loop

## Goal

Show all existing goals and the period behind each figure.

## Description

Use goal progress from the server, the reference ring and an accessible scrollable list ordered by deadline then name. Put missing deadlines last.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Visit Goals, switch months and verify only spending changes with the month. Show To date for savings and debt.
- [ ] Exercise multiple goals, no goals, zero progress, missing categories and safe zero-target presentation.
- [ ] Navigate back without losing category or period.

## Verification

- JVM test `goalsOrderAndLabelPeriods`
- Instrumented journey `goalProgressFollowsItsBasis`
- [Visual review guide](../../design/references/README.md) · [goals](../../design/references/goals.png)

## Dependencies

- [Explore category planets](16-insights-picker.md)
