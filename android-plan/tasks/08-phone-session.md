# 08 · Connect the signed staging client

D2 · First live read · Android

## Goal

Authenticate, protect and renew a phone session.

## Description

Implement the supervised staging configuration, AppAuth callback and secure credentials. Keep the debug fixture session independent. Follow the access section of the brief.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Instrument sign-in, cancellation and local unlock with a test identity. Inspect signed-out and covered screens manually because no matching art exists.
- [ ] Test cold start, return at 4:59 and 5:00, sleep, rotation, prompt cancellation, device credential fallback and Recents.
- [ ] One renewal serves concurrent failures. Rejected or uncertain renewal requires sign-in. Offline sign-out clears state, explains remote status and offers web disconnect.

## Verification

- JVM test `sessionRenewalIsShared`
- Instrumented journey `privacyCoverPrecedesFinancialContent`

## Dependencies

- [Build the synthetic Android baseline](02-android-baseline.md)
- [Authorize and disconnect a phone](04-phone-grants.md)
