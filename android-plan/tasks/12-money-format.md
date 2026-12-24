# 12 · Localize money without changing value

D3 · Shared state, Balance and Activity · Loop

## Goal

Display and parse accurate amounts under regional settings.

## Description

Use integer hundredths, a locale-aware formatter and parser shared by all screens. Carry raw draft locale when the device format changes.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Switch US to German and a region with no currency fractions while preserving 5020. Handle an unknown currency without guessing.
- [ ] Accept the local decimal separator, enforce positive magnitude and precision, reject malformed and oversized input.
- [ ] Test negative totals, grouping, signs, suffixes and changed draft locale.

## Verification

- JVM test `localeSwitchPreservesHundredths`

## Dependencies

- [Verify sign-in through Balance](10-first-proof.md)
