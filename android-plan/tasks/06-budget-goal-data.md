# 06 · Resolve budget dates, goals and duplicates

D2 · First live read · Django

## Goal

Return complete supplemental data without duplicating ledger rows.

## Description

Reuse website allocation, duplicate and goal helpers where semantics match. Derive date-based line IDs and extra rows separately from the ledger.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Check limits with zero spend, no limits, exact exhaustion, excess and the cross-month empty ledger example.
- [ ] Verify capped savings, spending by assignment, debt from creation, missing category, no goals and zero targets.
- [ ] Three identical records count as two extra until reviewed. Different text or account stays separate.

## Verification

- Django test `test_budget_links_and_goal_periods`

## Dependencies

- [Compute exact monthly results](05-month-arithmetic.md)
