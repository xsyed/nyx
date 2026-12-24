# 16 · Explore category planets

D4 · Insights · Loop

## Goal

Display a stable category selection across months.

## Description

Implement the layered Flyby scene with stable ID mapping, fixed All, scrollable icons and searchable picker. Use the approved framing and timing table.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Open Housing, scroll without changing selection, choose Travel, switch to November and retain Travel at zero.
- [ ] Search 100 categories, select a result, delete the simulated category and fall back to a stable leader.
- [ ] Verify ties, zero denominator, month gap, scene clipping and motion interruption. Budgets and Goals remain reachable.

## Verification

- JVM test `selectionSurvivesZeroSpend`
- Instrumented journey `selectSearchAndRetainPlanet`
- [Visual review guide](../../design/references/README.md) · [housing](../../design/references/housing.png) · [travel](../../design/references/travel.png) · [all](../../design/references/all.png)

## Dependencies

- [Finish the shared shell](13-shell-navigation.md)
