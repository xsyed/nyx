# Nyx

Nyx is a personal Android companion to Django Expense Month for the Pixel 9. Its name comes from the Greek goddess of night and reflects the design’s dark skies, glowing charts and orbiting planets.

Nyx uses [Violet Veil](design/nyx-icons/violet-veil.svg) (H) as its launcher icon. The violet planet, moon and glint on the ring take their colors from Housing in Insights. The [icon gallery](design/nyx-icons/index.html) shows the full-color and themed versions.

Balance, Activity and Insights share one selected month. The website handles imports and setup.

On a cold launch with saved access, Nyx opens Android’s unlock prompt automatically. After cancellation, tap Unlock Nyx to retry. Summary and list amounts drop cents toward zero, except for nonzero amounts smaller than one unit. Editing and delete confirmation show the exact amount. Nyx matches category names to icons on the phone and keeps a small planet for unfamiliar names.

**Private Android release.** Install the signed `ca.scorptech.nyx` APK. Choose Sign in with browser, approve access and complete the website’s two-factor check. Android verifies the return link to scorptech.ca. Add, Edit and Delete affect your own website entries. Pull down to refresh or use Account on Balance. If a save is unconfirmed, retry the existing operation. After a restart, check Activity before entering it again. Account also lets you sign out. [Disconnect Nyx](https://scorptech.ca/expense-tracker/o/disconnect/) to revoke the account’s phone grants.

**Synthetic debug app.** Open Balance with the December 2026 example, inspect the daily chart, change months across tabs or open Recent to browse Activity. Insights lets you choose a category, explore the spending split, inspect dated budget entries and track goals. Account supports simulated sign-out. Add, Edit and Delete use an in-memory simulated server. Restarting the debug process resets the examples. The debug app has no live account access. The Pixel-9 feature queue remains disabled.

### Private updates

Use the same signing identity and application ID for each update. Increase the version code, run `./gradlew :app:assembleRelease :app:lintRelease :app:testReleaseUnitTest`, then sign the unsigned output with the private key outside the checkout. Verify the APK certificate against the website’s Android association before installing an update. Keep the keystore and its recovery credentials separate and outside Git.

The [Django deployment workflow](https://github.com/xsyed/expense-tracker/blob/master/deploy/README.md) runs on pushes to `master`. It tests Nyx sign-in and transactions with synthetic data and deploys the tested revision. Web startup uses `expense_month.nyx_personal`, runs migrations and verifies the Android client with `register_phone`.

Mobile changes require `NYX_MOBILE_WRITES=1` on the server and an active write grant. To suspend changes, set the flag to `0` in the server’s `.env` and recreate the web container. A failed release check restores the previous Compose configuration. Preserve the receipt table and any newer entries during database recovery.

### Run the debug app

Use JDK 17, Android SDK Platform 37.0 and Build Tools 36.0.0. Set `ANDROID_HOME` to the SDK directory. Use the dedicated Pixel-9 API 36 emulator as the only connected device. For the editor tests, enable the on-screen keyboard when a hardware keyboard is connected and turn off stylus handwriting so the decimal keypad appears.

```sh
./gradlew clean :app:assembleDebug :app:lintDebug :app:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest :app:installDebug
adb shell am start -S -W -n ca.scorptech.nyx.debug/ca.scorptech.nyx.MainActivity --es fixture balance
```

Use `activity`, `empty`, `load-error`, `review` or `privacy` in place of `balance`. For `review`, tap Recent and then the duplicate notice to open the simulated browser. In `load-error`, tap Try again to recover. Fresh launches reset the [synthetic examples](android-plan/fixtures/mobile-v1.json).

Launch `housing`, `travel` or `all` to inspect the category picker. Select Travel and step back to November to see the selection persist at zero. Use `split`, `detail`, `budgets` or `goals` for the corresponding Insights screens. Scroll Goals to see the remaining examples.

Launch `add`, `edit` or `delete` to inspect the editor or confirmation prompt. For `save-retry`, edit Groceries to 50.20, save and tap Retry save, then Reload totals. December should show $1,655 on Balance and $1,006 left in Budgets. For `delete-retry`, open Groceries and confirm deletion to try the same recovery steps. Use `save-error` to open an unconfirmed Metro pass edit directly.

### Offline session checks on an emulator

The [Batch E](android-plan/batch-e.md) read-only session opens Balance, Activity and Insights for the same selected month. Pull to refresh or choose Refresh in Account on Balance. A duplicate count is informational. Entries have no edit action and the tabs have no Add button. Sign out clears the session. For a visual check, append `--ez readOnly true` to a debug screen launch above. The staging window blocks screenshots.

Build the session screen and its instrumentation APK with the isolated emulator option. It uses the debug signing identity, the package `ca.scorptech.nyx.staging.emulator` and the reserved host `nyx-emulator.invalid`. It needs no tunnel, staging key or phone login. Synthetic account and clock behavior live in the test APK.

```sh
./gradlew --offline -PnyxEmulatorTest=true :app:testStagingUnitTest :app:lintStaging :app:assembleStaging :app:assembleStagingAndroidTest
```

Use a disposable Android virtual device. Set `AVD_SERIAL` to its emulator serial before running these commands. Keep the staging output from the emulator build separate from any supervised phone build.

```sh
(
  set -e
  case "$AVD_SERIAL" in emulator-[0-9]*) ;; *) exit 1 ;; esac
  test "$(adb -s "$AVD_SERIAL" shell getprop ro.kernel.qemu | tr -d '\r')" = 1
  adb -s "$AVD_SERIAL" install -r app/build/emulator/outputs/apk/staging/app-staging.apk
  adb -s "$AVD_SERIAL" install -r app/build/emulator/outputs/apk/androidTest/staging/app-staging-androidTest.apk
  adb -s "$AVD_SERIAL" shell am instrument -w \
    -e class ca.scorptech.nyx.EmulatorSessionTest,ca.scorptech.nyx.EmulatorCallbackTest,ca.scorptech.nyx.EmulatorInsightsTest,ca.scorptech.nyx.EmulatorPrivacyTest,ca.scorptech.nyx.EmulatorAccessibilityTest,ca.scorptech.nyx.EmulatorPerformanceTest \
    ca.scorptech.nyx.staging.emulator.test/androidx.test.runner.AndroidJUnitRunner
)
```

The session tests advance an injected clock across a real activity pause and resume. They simulate unlock results, read failures, account changes and the website disconnect action. The callback test delivers a synthetic denial through AppAuth. The accessibility and performance tests use synthetic months. Emulator timing includes test automation and cannot establish release performance. Real browser, biometric, sleep and hardware checks remain open.

### Isolated Pixel prompt check

On an unlocked test Pixel with a screen lock, install the two isolated APKs built with `-PnyxEmulatorTest=true` above. The following opt-in test uses a synthetic grant, waits for Android’s own Unlock Nyx prompt and dismisses it. Leave the prompt unanswered. No browser or server is involved.

```sh
adb -d shell am instrument -w -e systemPrompt true -e class ca.scorptech.nyx.PixelUnlockTest ca.scorptech.nyx.staging.emulator.test/androidx.test.runner.AndroidJUnitRunner
```

### Supervised read-only staging

The opt-in `ca.scorptech.nyx.staging` build connects only to the synthetic Django phone lab. The staging-only signing identity and assigned ngrok host live outside Git in the owner's private Android staging folder. The ordinary debug and release builds do not require these settings. Build the app and its supervised test APK separately from the synthetic debug suite.

```sh
./gradlew -PnyxStaging=true :app:assembleStaging :app:testStagingUnitTest :app:lintStaging
./gradlew -PnyxStaging=true -PnyxPixelTest=true :app:assembleStagingAndroidTest
```

On a physical Pixel 9 running Android 17, start the authorized Django phone test window and install the staging app and test APK. Check the staging host with `adb -d shell pm get-app-links --user current ca.scorptech.nyx.staging`. Continue only when the system reports `verified` and link handling is enabled. Run these supervised `PhoneJourneyTest` methods individually in separate instrumentation processes. Keep the same lab and app data throughout.

1. Start signed out. For `browserCancellationReturnsSignedOut`, tap Cancel on the browser consent page. Confirm no saved grant appears.
2. For `verifiedReturnDisplaysMonthNet`, complete the fresh browser challenge with the temporary Nyx password and one unused synthetic recovery code. The expected monthly balance displays as 770.
3. For `privacyCoverPrecedesFinancialContent`, perform the cold-start unlock privately on the phone. The test checks for hidden financial labels before unlock and verifies the monthly balance afterward.

Run `realTimeLockBoundaryAfterFreshSignIn` separately in a fresh 15-minute window, starting signed out. Complete the synthetic browser challenge promptly, then leave Nyx alone. The test recreates the activity, backgrounds it for 4:59 and again for 5:00, and checks that the latter return requires unlock. A short interval that crosses five minutes is inconclusive and fails the run. Do not change the phone clock or disable its screen lock.

Website control and the signed phone return require independent verification. The staging app has a separate local grant. Ending the lab discards it on the server. Keep staging credentials, account records, signing material and browser traces out of Git and evidence.

### Project references

- [Decisions and navigation](android-plan/brief.md) · [Glossary](CONTEXT.md) · [API and data model](android-plan/contract.md)
- [Phases and task checklists](android-plan/plan.md) · [Test strategy](android-plan/testing.md) · [Pixel-9 workflow](android-plan/automation.md)
- [Stream preview](design/stream-v1/Stream.html) · [Flyby preview](design/flyby-v1/Flyby.html) · [Screenshot guide](design/references/README.md)
- [Original requirements](design/detailed-design.md) · [Original architecture proposal](design/architecture.md)

The delivery brief and contract resolve later interview decisions. Keep source mockups intact. The original preview’s budget figures are illustrative.
