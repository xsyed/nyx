# 23 · Delete one confirmed entry

D5 · Writes and recovery · Django

## Goal

Remove the intended record with a recoverable receipt.

## Description

Implement scoped Delete with expected version and the same mutation boundary. Preserve learned rules.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] A stale timestamp or foreign owner cannot delete the record. Missing entries return a safe error.
- [ ] Repeat a completed delete after the row is gone and return the original receipt.
- [ ] Verify ledger, spending, budget, goals and duplicate count on the following read.

## Verification

- Django test `test_delete_retry_after_row_removal`

## Dependencies

- [Protect writes against repetition](20-receipts.md)
