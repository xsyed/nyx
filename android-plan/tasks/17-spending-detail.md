# 17 · Drill into spending

D4 · Insights · Loop

## Goal

Connect the accessible spending split and category entries.

## Description

Draw the donut and ranked rows from assignment-based buckets. Use the same filtered destination for View entries, list selection and segment taps.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Open Travel directly and through the split. Verify matching entries and Back origin.
- [ ] Verify Uncategorized, no expenses and an explicitly empty category without a misleading filled donut.
- [ ] All rows and controls remain accessible to TalkBack and scroll above the dock.

## Verification

- JVM test `spendingUsesAssignedRowsOnly`
- Instrumented journey `splitAndPlanetOpenSameEntries`
- [Visual review guide](../../design/references/README.md) · [split](../../design/references/split.png) · [detail](../../design/references/detail.png)

## Dependencies

- [Show Activity and recent entries](15-activity.md)
- [Explore category planets](16-insights-picker.md)
