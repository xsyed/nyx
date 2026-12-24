# 10 · Verify sign-in through Balance

D2 · First live read · Joint

## Goal

Stop early if real authentication or the first read fails.

## Description

Use a signed test APK, synthetic staging users and an Android 17 Pixel 9. Record sanitized observations and compare against saved rows.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Complete fresh browser verification and app return. Reconcile to the cent including fractional web rows.
- [ ] Exercise a remembered browser, denial to a second owner, cancellation, expiry, revocation, empty month and disconnected network.
- [ ] Record the evidence and clear this gate before automated feature batches.

## Verification

- Evidence record `stagingBalanceReconcilesToRows`

## Dependencies

- [Read a live staging balance](09-balance-read.md)
