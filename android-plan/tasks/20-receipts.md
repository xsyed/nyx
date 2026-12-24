# 20 · Protect writes against repetition

D5 · Writes and recovery · Django

## Goal

Guarantee a single committed result per operation.

## Description

Add a unique user-scoped receipt, canonical request comparison and atomic write boundary behind disabled-by-default mobile write access. Exercise with isolated test operations.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Verify identical concurrent requests using separate SQLite connections produce one result. Detect a changed target, payload or method.
- [ ] Inject rollback and transient contention. No partial receipt or learned rule survives failure.
- [ ] Replay a completed operation before row lookup, while enforcing owner and scope. Test migration and rollback compatibility.

## Verification

- Django test `test_receipts_serialize_retries`

## Dependencies

- [Confirm wire examples](01-contract-examples.md) for isolated Batch D service tests.
- [Verify sign-in through Balance](10-first-proof.md) before connecting mobile writes. Batch D leaves access disabled.
