# 04 · Authorize and disconnect a phone

D2 · First live read · Django

## Goal

Grant limited access after a browser login with fresh 2FA.

## Description

Implement the grant boundary described in the brief, including Toolkit configuration, scope checks, idle enforcement, revocation and the authenticated website disconnect action.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Remembered login still requires a fresh code once. Verify recovery code, cancellation, state, exact callback, PKCE and rate limits.
- [ ] Verify access expiry, rotation, reuse rejection, idle boundary, explicit disconnect, password and 2FA resets and browser logout independence.
- [ ] Validate staging certificate association at the exact host-root URL and preserve CSRF and normal website behavior.

## Verification

- Django test `test_phone_grant_requires_fresh_verification`

## Dependencies

- [Prepare isolated Django staging](03-staging-runtime.md)
