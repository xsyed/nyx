# 21 · Add an entry atomically

D5 · Writes and recovery · Django

## Goal

Save valid income and expenses, including the first entry of a missing month.

## Description

Implement scoped Add with exact amount, description, date, direction, account and category validation. Reuse validation for edits.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Create a missing month once and return its affected periods. Invalid Add creates neither record.
- [ ] Check blank and long descriptions, date bounds, invalid amounts, category compatibility and foreign choices.
- [ ] Replay the add after losing the response. Exactly one entry exists and no merchant rule was learned.

## Verification

- Django test `test_add_month_and_entry_once`

## Dependencies

- [Protect writes against repetition](20-receipts.md)
