# 29 · Verify a private APK update

D6 · Regression and private release · Joint

## Goal

Deliver an updatable signed APK only under separate release authorization.

## Description

Review runtime, recovery, host and signing prerequisites. Pin compatible versions. Back up the signing key outside Git. Verify the production certificate association, staged install and update path.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Verify release identity, lack of debug controls, redacted logs, protected backups and signed in-place upgrade on Android 17.
- [ ] Obtain explicit rollout approval before production actions. Verify read-only first and enable writes only after sign-off.
- [ ] Record version, update, disconnect and rollback steps. Disable writes first on failure. No Play publishing or automatic push.

## Verification

- Evidence record `privateUpgradePreservesAccess`

## Dependencies

- [Rehearse website and phone together](28-joint-rehearsal.md)
