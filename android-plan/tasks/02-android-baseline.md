# 02 · Build the synthetic Android baseline

D1 · Baseline and staging · Android

## Goal

Establish a reproducible debug build and real instrumentation before automation.

## Description

Create one Kotlin app module, dependency catalog, wrapper, test dependencies and debug-only fixture launcher. Include all libraries needed by the subsequent queue. Use the real Android Loop setup dry run and review preserved files.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Verify the launcher label reads Nyx, the release application ID is `ca.scorptech.nyx` and the installed debug package is `ca.scorptech.nyx.debug`.
- [ ] Clean assembly, lint, JVM and connected smoke checks pass with fresh XML and a successful launcher result.
- [ ] Launch the three-tab shell, tap Activity, Insights and Balance, then inspect native insets and the privacy cover against all three references.
- [ ] Reset the fixed clock, data, owner, locale and animation state for each named fixture. Release has no fixture controls or debug identity.
- [ ] Review the baseline, installed actions and tests before asking for batch approval.

## Verification

- JVM test `baselineUsesSyntheticData`
- Instrumented journey `pixelShellOpensBalance`
- [Visual review guide](../../design/references/README.md) · [balance](../../design/references/balance.png) · [activity](../../design/references/activity.png) · [housing](../../design/references/housing.png)

## Dependencies

- [Confirm wire examples](01-contract-examples.md)
