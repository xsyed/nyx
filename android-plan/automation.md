# Pixel-9 review workflow

## Planning state

Run `python3 android-loop.py --validate-plan` to inspect queue files without executing the runner. Run `python3 android-plan/checks/test_workflow.py -v` from the project root for task, fixture and isolated Git checks. Neither command requires an Android build.

The queue is disabled. No Gradle project existed at intake. The skill's setup dry run requires a real wrapper and application source tree. The runner, project actions and worker/reviewer instructions are staged from the bundled Android Loop templates. Keep the local runner's commit and fixture adaptations during setup. No substitute module or wrapper is needed for planning.

| Setting | Value |
| --- | --- |
| Git | Local main. No origin. Separate Django checkout. |
| Gradle | Root `.`, module `:app`, variant `debug` |
| Launcher | `ca.scorptech.expense.debug/ca.scorptech.expense.MainActivity` |
| Only AVD | Pixel-9, API 36, 1080 × 2424 pixels, 420 dpi, font scale 1.0 confirmed by ADB |
| Screenshot setup | Portrait, dark theme, en-US, normal display size, no decorative motion, gestures, synthetic clock 2026-12-24 |
| Release check | Physical Pixel 9 on Android 17, separate staging identity and a private upgrade test. Emulator results alone cannot clear this gate. |

## After explicit baseline approval

1. Create the real module and wrapper in the baseline task. Install SDK 37 and compatible tools. The inspected SDK has platforms 35 and 36. Keep Pixel-9 intact. Check JDK compatibility, Codex CLI authentication, licenses, dependency pins and the dedicated test profile.
2. Run the bundled setup from this Git root, first with `--dry-run`, then without it. Preserve the customized runner, queue, task files, AGENTS.md and actions. Review any new file before committing.

   ```sh
   python3 "$HOME/.codex/skills/android-loop/scripts/setup.py" --module app --variant debug --avd Pixel-9 --component ca.scorptech.expense.debug/ca.scorptech.expense.MainActivity --dry-run
   ```

3. Supply the deterministic debug launcher, Gradle checks and a real instrumented smoke journey. Read fresh reports and inspect the device capture. Use only synthetic records for screenshots. Verify all staging controls are absent in release. No access tokens, staging accounts or private data in the loop.
4. Obtain approval for the tested baseline and exact ordered batch. Restrict the live queue to that batch, verify all external dependencies, set approved only on that instruction and commit the reviewed configuration locally. Require a clean checkout, no other connected device, no other runner and no concurrent edits. Never start from a worker or reviewer.
5. Preflight, then pilot one approved task. Inspect evidence before increasing to at most three per invocation. Use matching limits within the approved batch.

   ```sh
   python3 android-loop.py --check --start-emulator --limit 1
   caffeinate -i python3 android-loop.py --start-emulator --limit 1
   caffeinate -i python3 android-loop.py --start-emulator --verify-only
   ```

6. Inspect `.android-loop/state.json` and the referenced attempt directories. Check the source diff, XML for the named methods, PNG pairs and reviewer verdicts. Replay after the batch. Replay does not implement, commit or change acceptance. Disabled or skipped tests cannot provide evidence.
7. On failure, stop with edits intact. Inspect logs and Git status before resuming. Ctrl+C interrupts. Creating `.android-loop/STOP` stops at a command boundary. Never delete state to get a pass. For a new batch archive prior evidence outside Git and prepare a new reviewed baseline.

The Android runner is scoped to app/src. Build system changes, Android credentials, Django, real browser authorization, staging, physical phone checks and release work are supervised separately. No scheduled runner, GitHub push, signing or publishing action is installed.

## Project-specific adaptations

Each screenshot launches the debug component with `--es fixture <state>` and a fresh process. The debug-only fixture factory must seed exactly the state named in queue.json. A fixture name matches the reference basename. It prepares a deterministic view, independent of past tests. The instrumented journey must still navigate through the real controls and assert the outcome. Never rely on a screenshot to prove a save, unlock or server result.

The coordinator checks the reviewed worktree, stages only app/src and makes a local commit after PASS. Every successful task records the resulting HEAD and evidence together. An already clean pass reuses HEAD. Failed checks, unreviewed changes, an unexpected index, an out-of-scope edit or commit failure stop progress. Inspect partial edits and index before resuming. No automatic reset, stash, push or signing. Check that baseline and hook changes leave a clean tree. Continue to use normal Git hooks.
