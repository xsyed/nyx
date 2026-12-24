# Nyx

Nyx is a personal Android companion to Django Expense Month for the Pixel 9. Its name comes from the Greek goddess of night and reflects the design’s dark skies, glowing charts and orbiting planets.

Nyx uses [Violet Veil](design/nyx-icons/violet-veil.svg) (H) as its launcher icon. The violet planet, moon and glint on the ring take their colors from Housing in Insights. The [icon gallery](design/nyx-icons/index.html) shows the full-color and themed versions.

Balance, Activity and Insights share one selected month. The website handles imports and setup.

**Synthetic debug app.** Open Balance with the December 2026 example, inspect the daily chart, change months across tabs or open Recent to browse Activity. Insights lets you choose a category, explore the spending split, inspect dated budget entries and track goals. Account supports simulated sign-out. Entry drafts stay in memory and cannot be saved. The release variant stays covered until authorization is implemented. Neither variant connects to a live account. The Pixel-9 feature queue remains disabled pending the [first live read](android-plan/tasks/10-first-proof.md) and batch review.

### Run the debug app

Use JDK 17, Android SDK Platform 37.0 and Build Tools 36.0.0. Set `ANDROID_HOME` to the SDK directory. Use the dedicated Pixel-9 API 36 emulator as the only connected device.

```sh
./gradlew clean :app:assembleDebug :app:lintDebug :app:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest :app:installDebug
adb shell am start -S -W -n ca.scorptech.nyx.debug/ca.scorptech.nyx.MainActivity --es fixture balance
```

Use `activity`, `empty`, `load-error`, `review` or `privacy` in place of `balance`. For `review`, tap Recent and then the duplicate notice to open the simulated browser. In `load-error`, tap Try again to recover. Fresh launches reset the [synthetic examples](android-plan/fixtures/mobile-v1.json).

Launch `housing`, `travel` or `all` to inspect the category picker. Select Travel and step back to November to see the selection persist at zero. Use `split`, `detail`, `budgets` or `goals` for the corresponding Insights screens. Scroll Goals to see the remaining examples.

### Project references

- [Decisions and navigation](android-plan/brief.md) · [Glossary](CONTEXT.md) · [API and data model](android-plan/contract.md)
- [Phases and task checklists](android-plan/plan.md) · [Test strategy](android-plan/testing.md) · [Pixel-9 workflow](android-plan/automation.md)
- [Stream preview](design/stream-v1/Stream.html) · [Flyby preview](design/flyby-v1/Flyby.html) · [Screenshot guide](design/references/README.md)
- [Original requirements](design/detailed-design.md) · [Original architecture proposal](design/architecture.md)

The delivery brief and contract resolve later interview decisions. Keep source mockups intact. The original preview’s budget figures are illustrative.
