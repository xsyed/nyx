# 09 · Read a live staging balance

D2 · First live read · Android

## Goal

Map an authenticated month snapshot to the first Balance amount.

## Description

Use the repository interface, typed HTTP client, serialization and local calendar. This supervised integration step wires the first remote route and keeps the synthetic launcher available.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Decode example payloads including nullable fields, unsupported input and exact Long values.
- [ ] Navigate from verified callback to Balance and assert the exact month and amount. Inspect the amount region against the reference.
- [ ] A failed request displays unavailable with Retry. An empty successful ledger may display zero.

## Verification

- JVM test `snapshotDecodesExactAmounts`
- Instrumented journey `verifiedReturnDisplaysMonthNet`
- [Visual review guide](../../design/references/README.md) · [balance](../../design/references/balance.png)

## Dependencies

- [Serve exact periods and choices](07-month-api.md)
- [Connect the signed staging client](08-phone-session.md)
