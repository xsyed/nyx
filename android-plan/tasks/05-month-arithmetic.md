# 05 · Compute exact monthly results

D2 · First live read · Django

## Goal

Produce the ledger, daily series and spending totals without rounding errors.

## Description

Build pure aggregation helpers from exact saved rows, scoped to the assigned expense month. Use testing scenarios 1–3 and the domain glossary.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Verify every Stream period and the five-row example to the hundredth, including savings, unassigned and missing categories.
- [ ] Cover first and last point adjustments, one day, flat and negative series, leap years, future entries and ID references.
- [ ] Check each closing value independently and ensure the final point equals net.

## Verification

- Django test `test_month_totals_match_closing_points`

## Dependencies

- [Confirm wire examples](01-contract-examples.md)
