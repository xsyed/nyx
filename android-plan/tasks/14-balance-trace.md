# 14 · Inspect daily balances

D3 · Shared state, Balance and Activity · Loop

## Goal

Make the glowing trace readable and accessible.

## Description

Render real points with cached non-overshooting geometry, accessible inspection and reduced motion. Use the approved rolling figure and ambient timing.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Drag, release, tap to pin, unpin and switch month. Assert amount and date at each step.
- [ ] Inspect both adjusted endpoints through semantics and verify real dates and signs without double counting.
- [ ] Exercise one point, a flat line, negative crossing and day navigation without gestures.

## Verification

- JVM test `traceGeometryPreservesExtrema`
- Instrumented journey `scrubPinAndResetBalance`
- [Visual review guide](../../design/references/README.md) · [balance](../../design/references/balance.png)

## Dependencies

- [Finish the shared shell](13-shell-navigation.md)
