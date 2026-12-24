# 28 · Rehearse website and phone together

D6 · Regression and private release · Joint

## Goal

Prove real staging writes, performance and recovery.

## Description

Batch D covers only a synthetic rehearsal of the shared examples and read-only boundary in Django tests. Keep mobile writes disabled. This leaves the joint rehearsal open.

For the later, separately authorized rehearsal, enable writes for isolated staging accounts only. Use a release-like Pixel build and the existing web UI. Verify the testing strategy scenarios against actual rows.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Reconcile create, edit, delete, CSV learning, duplicate review and conflicts through the proxy. Drop a response after commit and inspect database counts.
- [ ] Review screen reader, large text, keyboard, preview privacy, weak network, sleep and signed link return. Record startup, query, size, frame and memory measurements.
- [ ] Rehearse disabling writes and grants, web login and import continuity and preservation of newer entries during rollback.

## Verification

- Evidence record `stagingWebAndPhoneAgree`

## Dependencies

- [Verify sign-in through Balance](10-first-proof.md) before the live rehearsal
- [Create](21-create.md), [Edit](22-edit.md) and [Delete](23-delete.md)
- [Replay the complete synthetic journey](27-regression.md)
