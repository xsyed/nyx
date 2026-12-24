# Nyx · Batch E

The owner approved E1 through E5 in order before the physical task 10 checks. Use Android Loop under supervision because the debug queue cannot build the isolated staging variant. Keep that queue disabled. Use a fresh worker and independent reviewer for each step, with coordinator verification, local commits and final replay.

Only the Pixel-9 AVD, API 36 at 1080 × 2424, 420 dpi, dark theme, en-US and synthetic data are in scope. Use the staging emulator package `ca.scorptech.nyx.staging.emulator` with `-PnyxEmulatorTest=true`, synthetic session injection in the test APK and no external services. Keep the staging window secure. Compare the same read-only shell with deterministic debug fixtures on `ca.scorptech.nyx.debug` against the [original references](../design/references/README.md). Both packages launch `ca.scorptech.nyx.MainActivity`. State the origin of captures. Debug editor simulations stay separate. Never expose a write action or production link in the read-only shell.

| Step | Required result | JVM test | Emulator journey | Reference fixtures |
| --- | --- | --- | --- | --- |
| E1 · 08, 09, 11, 13 | Unlock to the shared month and three tabs. Reuse one read, sign out from Account and exclude editor controls. | readOnlySessionOwnsShell | unlockToReadOnlyTabs | balance |
| E2 · 11, 14, 15 | Use exact requested periods and wire data for the trace, Recent, Activity, date grouping, empty months and safe duplicate counts. | readOnlyPeriodNavigation | browseReadOnlyActivity | balance, activity, empty |
| E3 · 16–19 | Navigate planets, category entries, split, budgets and goals. Preserve explicit choices and distinguish assignment from budget dates. | readOnlyInsightsUseSnapshot | browseReadOnlyInsights | housing, split, budgets, goals |
| E4 · 08, 11, 27 | Handle failed refresh, stale and denied data, grant changes, expiration, lock and delayed responses on every tab. | readOnlySessionIsolation | readOnlyPrivacyAndRecovery | activity, load-error |
| E5 · 27, 28 | Replay journeys, check accessibility and large text, and measure ordinary and heavy synthetic months. | largeReadOnlySnapshot | largeReadOnlyJourney | balance, activity, housing |

Read [the brief](brief.md), [contract](contract.md), [test scenarios](testing.md) and the relevant numbered tasks. For screenshots use the reference basename as the debug fixture and enable read-only rendering. Use the December 2026 fixture, reduced motion and normal display scale. Compare hierarchy, text, insets, accessibility and any intentional differences. Account and lock have no matching art. Preserve all prior tests and existing security boundaries.
