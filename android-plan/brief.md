# Nyx · Android delivery brief

The official app name is **Nyx**. Use this exact spelling for the Android launcher label and wherever the app names itself. Stream and Flyby remain the names of the design references.

The approved launcher icon is [H · Violet Veil](../design/nyx-icons/violet-veil.svg) for both debug and release. Keep the dark sky separate from the ringed violet planet, moon and glint. The privacy cover uses the same foreground. The [adaptive icon](../app/src/main/res/mipmap-anydpi/nyx.xml) supplies a distinct monochrome silhouette for themed launchers.

## Completed synthetic Android batches

The owner approved tasks 11–15 on the reviewed baseline at `9f59c0c` and tasks 16–19 on `08ec084`. Tasks 24–27 used simulated server writes on the reviewed baseline at `9b10739`. All three batches passed independent review and Pixel-9 replay with synthetic data. Keep the release entry point covered and simulated sessions, browser returns and failures confined to debug or tests.

## Batch D · Isolated Django preparation

The owner approved preparing tasks 20–23 before completing the physical checks in task 10. Receipt, Add, Edit and Delete services passed independent review in the separate Django lab using synthetic databases. Only tests supply write permission. The Android editor still uses simulated data, and the staging phone grant remains read-only. The [approved sequence](plan.md) leaves the physical sign-in checks, live integration and joint rehearsal open.

## Batch E · Read-only Android integration

[Batch E](batch-e.md) connects the staging session to Balance, Activity and Insights. The five steps passed independent review with synthetic data on the dedicated emulator. In this scope the duplicate notice has no website action, entries are read-only, and Account offers Refresh and Sign out. Simulated editing remains in debug. The live sign-in gate, joint rehearsal and private release still require separate authorization.

## Batch F · Private installation

The owner approved connecting the live website, signing a private APK and installing it on the Pixel 9. The revised access rule allows any active user to authorize Nyx with a fresh second factor. Each grant can read and change only that user’s own records. The signed release shares the authenticated screens with staging. Only release enables the editor when Django confirms write access. Debug remains simulated and staging remains read-only. The original extended rehearsal and update checklists are separate from the first install.

## Agreed scope

- Plan the Android client here and the server changes in the existing django-expense-month project together. Keep both sets of tasks here. Execute and commit changes separately within their owning repositories.
- Preserve the [domain rules](../CONTEXT.md), [design](../design/detailed-design.md) and [architecture proposal](../design/architecture.md). Confirmed decisions here take precedence over proposals.
- While unlocked and visible, Nyx retains the selected month and draft in memory and preloads both adjacent months within the navigation bounds. Reuse only an exact match for the authorized owner, requested period and local day. Show a matching preview immediately with a refresh indicator, or join its pending load. Clear adjacent months on leaving the app, sign-out, access loss, explicit refresh and before a write. Require a fresh read and current permissions before saving. On disconnection show the same user's selected month only while unlocked, label it out of date and offer Retry. Hide figures for a different month. Preserve the draft and require connectivity for Save. No durable ledger, draft storage or offline write queue.
- Make local Git commits for reviewed planning changes. Wait for the owner's GitHub URL and branch before linking origin or pushing. No release signing, deployment or production access during planning.
- Use the system browser, fresh 2FA per grant and a verified HTTPS return. Renew silently during regular use. End the grant after 30 inactive days. Keep the five-minute background lock, require local unlock on a cold return with saved authorization and hide all money and drafts until unlocked.
- Use `ca.scorptech.nyx` for the Kotlin base package, Android namespace and release application ID. The debug application ID is `ca.scorptech.nyx.debug`. Both variants launch `ca.scorptech.nyx.MainActivity`.
- Step one calendar month at a time, gaps included. Compute bounds over the phone’s current month, all owned expense months and relevant budget dates. Read the exact requested month. A first valid Add creates a missing month atomically. A ledger with no entries can still have budget spending.
- Use the phone’s local calendar for the opening month and Add default. Keep saved dates as calendar dates across time zones. This supersedes the server-selected current month in the original design.
- A profile button at the upper right of Balance opens an Account sheet with Sign out. Reserve a full 48 dp target beside or above the amount. The three destinations stay unchanged.
- Default Add to local today, the final calendar day in a past month or day one in a future month. Validate new and changed dates against the entry's assignment. Keep legacy dates on unrelated edits, even from budget detail.
- When changing both description and category on an existing entry, learn the final saved description. For an unconfirmed save or deletion, retry exactly the same intent and key. Never auto-replay on launch. Check Activity first after process loss.
- One Android Gradle module with feature packages. Prove a real browser grant and exact Balance read on an isolated HTTPS staging host after the synthetic baseline. Give staging its own database, OAuth client, link association and signed test build. Stop the delivery sequence if this proof fails.

## Application structure

The following engineering defaults complete the design for review. Exact toolchain versions depend on the first authorized build. The minimum API reflects the dedicated emulator and personal device scope.

| Part | Design |
| --- | --- |
| Build | Kotlin, Gradle Kotlin DSL, one :app module, version catalog, pinned compatible stable toolchain and Compose BOM. Start with JDK 17, minSdk 36 for Pixel-9, compileSdk and targetSdk 37 for [Android 17](https://developer.android.com/about/versions/17/setup-sdk). Verify the combination before pinning in the baseline. |
| Shell | One MainActivity and Jetpack Compose with lifecycle-aware collection. ShellState selects one visible destination and a saveable state holder retains scroll within the unlocked session. Constructor injection from a small app container. |
| Packages | feature.balance, feature.activity, feature.insights, feature.editor and feature.access own rendering and events. Shared month, data, access and designsystem packages own state, transport, identity and reusable visuals. No feature imports another feature's data implementation. |
| Month | An account-scoped MonthViewModel exposes one immutable StateFlow. A MonthRepository interface isolates coroutines, Retrofit, OkHttp, Kotlin serialization and DTO mapping. Inject clock, auth session, dispatchers and repository for tests. Editor owns the draft and pending change separately. |
| Rendering | Custom dark theme over accessible Compose primitives. LazyColumn and LazyRow, Canvas charts and cached layered artwork. Bundle licensed fonts and icons. Follow the [visual and motion table](../design/detailed-design.md#3-visual-and-motion-specifications), including timing targets, 24 planet studies, reduced motion and a high-contrast option. |
| Server | Existing Django and SQLite, small versioned JSON views with shared Python calculations and validation, compatible proxy methods and owner-scoped access. Use the [contract](contract.md) and [recovery policy](../design/architecture.md). Keep all business calculations on the server. |

## Journey and boundaries

1. Signed out → browser → verified return → current Balance. On a cold launch with a saved grant, show the system unlock prompt once automatically. Cancellation leaves Unlock Nyx available for a manual retry. Warm return retains the tab, period, scroll and draft after any required unlock. Show a privacy cover first. Cancel stays covered or signed out.
2. Balance shows income and expenses directly below the main amount, followed by the trace, month selector, budget when configured, two recent entries and Add. Use dim 11 sp Income and Expenses labels. Keep the amounts and icons prominent. Recent opens Activity. Balance shows the budget bar and remaining amount. Budget opens Budgets with the percentage used and Back to Balance. A row opens the editor over its origin. The account sheet owns Sign out.
3. Activity groups by full actual date with newest ID first for ties. Activity and Recent show the category first at 14 sp and the signed amount alongside it. The dim 10 sp description below fits at most 30 visible characters in Activity and 20 in Recent, including any ellipsis. Keep the full description for the editor and TalkBack. A positive duplicate notice opens the authenticated website at the fixed host and /expense-tracker/months/{month_id}/, without credentials in the URL. Refresh on return. Display no banner at zero.
4. Insights → category entries, All search sheet, Spending split → category entries, Budgets → dated category entries, Goals. Rank the category rail, All and Spending split by spend descending, then name and ID. Keep zero-spend choices available at the end of the rail and All. Recompute the largest share until an explicit choice. Show the selected amount prominently beside the planet. Omit spending percentages from the category and entry views. Match category names locally to familiar icons and use an ID-based small planet for unknown categories. Reserve the grid for All and use an empty circle for Uncategorized. Preserve the selected ID across periods including zero spend, reset if deleted or on a fresh session.
5. Back dismisses the keyboard, nested prompt or picker, editor or sheet, then detail to its origin. Confirm a changed draft before dismissal by Back, close, swipe or outside tap. Root Activity and Insights return to Balance. Back at Balance exits. Tab switches retain the month and per-tab scroll. Switching month resets incompatible scroll and pinned inspection.
6. Refresh on launch, period change, foreground return and pull. Reuse on tab switches. Distinguish loading, stale, failed, confirmed empty, no spending, no limits and no goals. Keep navigation, Budgets and Goals available independently. For display, truncate money toward zero to whole units. Keep two decimal places for nonzero magnitudes below one unit, entry editing and delete confirmation. Preserve exact hundredths in calculations and across regional changes.
7. Keep [Stream's editor and Flyby behavior](../design/detailed-design.md#2-the-experience-on-the-phone), including the six compatible shortcuts, full picker, localized amount, actual date, optional account, original-value deletion prompt and Keep. Use the native decimal keyboard. Historical spending and budget drill-downs use their own predicates.

The MVP excludes CSV imports, duplicate resolution, bulk changes, setup of categories, budgets, accounts or goals, forecasts, AI, multi-device synchronization, month transfers, offline mutations and Play distribution. The website continues to own setup and imports. The phone needs internet and supported system biometric access. No storage, contacts, location or notification permissions are needed.

## Access and release

Use AppAuth and Django OAuth Toolkit with a public client, external browser, authorization code, PKCE S256, validated state and exact registered HTTPS redirect. Apply [native OAuth guidance](https://www.rfc-editor.org/rfc/rfc8252.html) and [token security guidance](https://www.rfc-editor.org/rfc/rfc9700.html). Bind fresh 2FA to the grant once. Preserve web CAPTCHA, CSRF and attempt limits. Verify the [App Link association](https://developer.android.com/training/app-links/configure-assetlinks) at the host root with no redirect. Register only the staging certificate on staging and the release certificate on production. Use separate staging and production registrations. Never embed a client secret.

Use a 15-minute access token in memory, rotating refresh credentials protected by Android Keystore, one coordinated refresh and explicit server-side idle enforcement. No background keep-alive. Reject revoked grants, invalidate on password or 2FA reset and keep browser logout independent. On uncertain rotation require sign-in. Clear all local state on sign-out even when offline. Tell the user when server revocation is unconfirmed and point to the web disconnect action. Hide Recents and logs. Measure elapsed time including sleep, excluding configuration changes and prompt transitions. Accept strong biometrics or screen lock only.

Keep debug fixtures isolated from staging. Only synthetic test accounts in staging. Hostname, DNS, signing key location and actual runtime are setup inputs for authorized work. No production change, public hosting, key creation or release installation is authorized by this plan.

## How to review

- [Delivery phases and tasks](plan.md) · [Data and API](contract.md) · [Testing](testing.md) · [Pixel-9 setup](automation.md)
- [Screen references](../design/references/README.md) · [Synthetic data](fixtures/stream.json) · [Runner queue](queue.json)
