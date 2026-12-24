# Nyx · Detailed design and delivery plan

See the [interview decisions](../android-plan/brief.md) and [numbered tasks](../android-plan/plan.md) for the current plan. The original acceptance examples and visual measurements below remain the reference.

**Planning draft for a personal Pixel 9 running Android 17**  
[Stream · combined preview](stream-v1/Stream.html)  ·  [Flyby · Insights reference](flyby-v1/Flyby.html)  ·  [Architecture and recovery](architecture.md)  ·  [Domain glossary](../CONTEXT.md)

The app answers three questions. How much did I keep this month? What did I spend it on? Can I fix this entry before I forget? A signed APK connects to the same Django account as the website. Imports and bulk work stay on the web. This document describes future work. No app, backend, production or device changes are included.

**Confirmed** · Stream, Flyby, the five-minute lock, automatic merchant learning, regional currency display, web budget rules, website duplicate review and the first Insights category.  
**Confirmed chart rule** · The last point equals the monthly balance. Inspecting a point reveals the real dates of any entries from outside the month.  
**Proposed** · The technical contract, motion timings, server session lifetimes, recovery behavior and delivery sequence.

[Numbers](#1-decisions-that-determine-the-numbers) · [Screens](#2-the-experience-on-the-phone) · [Motion](#3-visual-and-motion-specifications) · [Components and API](#4-proposed-implementation-boundaries) · [Sign-in and release](#5-identity-delivery-and-safety) · [Milestones](#6-milestones-and-evidence)

## 1. Decisions that determine the numbers

| Figure | Which records count | What the user sees |
| --- | --- | --- |
| Monthly balance | Income less all expenses assigned to the expense month. Unassigned rows contribute neither. | The largest number on Balance. No carried balance or estimate of cash on hand. |
| Spending split | All expenses assigned to the expense month, including savings transfers and uncategorized expenses. | Each amount as a share of all expenses. Keep income separate. |
| Budget left | Sum of the user’s category limits less spending in those categories **dated** in the selected month. | One row on Balance. The bar shows covered spending divided by allocations. Negative remaining becomes “over”. |
| Activity | All entries assigned to the expense month, grouped by their actual dates. | Newest date first, then descending transaction ID for stable ties. |
| Goals | Spending uses the selected expense month. Savings and debt follow the existing progress rules across dates. | Label monthly spending with its period and longer goals “To date”. |

**Why there are two month rules.** A January 1 Food expense of 45 assigned to December reduces December’s net by 45 and appears in its Activity and Food split. It reduces January’s Food budget by 45 if Food has a limit. A budget row opened in January must show that dated expense even when January’s ledger is empty. Label any cross-month entry with its assigned month and actual date. Do not change its assignment on save.

**Which purchases use the budget.** With a total monthly limit of 1,000, category allocations of 600, covered spending of 300 and spending elsewhere of 100, show **300 left** and **50% used**. The other 100 still lowers monthly balance. Use current category limits when viewing old months because Django has no historical limit snapshots. Include limits with zero spending. If there are no category budgets, omit the Balance budget row and show “No category budgets” in Insights. A configured limit that is exhausted still shows zero left.

[Expense month and transaction models](../../django-expense-month/core/models.py) · [Web Insights budget calculation](../../django-expense-month/core/views_insights.py) · [Limit settings](../../django-expense-month/core/forms.py) · [Goal calculations](../../django-expense-month/core/goal_progress.py)

### Acceptance example from the approved design

Use the synthetic December entries from [Stream](stream-v1/stream-source.html). Keep the approved layout. The following figures supersede the mockup’s illustrative calculations and any older design notes.

| December example | Opening month | After changing Groceries from 45.20 to 50.20 |
| --- | ---: | ---: |
| Income | 4,200.00 | 4,200.00 |
| Expenses | 2,540.00 | 2,545.00 |
| **Monthly balance** | **1,660.00** | **1,655.00** |
| Housing / Food / Transport / Other | 1,100 / 520 / 340 / 29 | 1,100 / 525 / 340 / 29 |
| Total category limits | 3,000.00 | 3,000.00 |
| Spending in those four categories | 1,989.00 | 1,994.00 |
| **Budget left** | **1,011.00** | **1,006.00** |
| Transport over its 300 limit | 40.00 | 40.00 |
| Largest category | Housing | Housing |

The original Budget row shows 460 left because it subtracts all expenses. The 551 spent outside these limits explains the difference. After editing, verify both screens, the final trace value, the Food split, and the matching web record. Changing a different, unbudgeted purchase by 5 should move the balance by 5 and leave the budget untouched.

## 2. The experience on the phone

### Launch and navigation

1. A new install opens a restrained dark sign-in view. One action opens the existing Django login in the browser. On a verified return, land on the current Balance. Canceling returns to a signed-out screen.
2. A returning user with a valid session opens Balance on a fresh launch. A brief return to the running app preserves the selected tab, month, scroll and draft. After five minutes away, hide all financial content until the Android biometric or device credential prompt succeeds.
3. The dock always contains Balance, Activity and Insights. The three tabs share the selected month. Propose adjacent calendar months, including empty gaps, from the earliest available period through the current month. Include any later existing months. A year boundary moves December to January. Never silently substitute the latest populated month.
4. Pull to refresh or return from a web import to reload. Changing tabs reuses the same snapshot. Show the selected period while loading. Hide stale figures for a different period. A failed load shows Retry and an unavailable amount. Only a successful empty result can display zero.
5. Back closes the keyboard, then the current sheet or detail, then returns to the main tab. Confirm before abandoning a changed draft. Keep sign-out in a small Account sheet outside the dock. Its exact entry point remains a proposal.

### Balance

- Start with the number, using a screen-reader label for its meaning and month. Income uses mint ↙ and expenses use coral ↗. Keep sign and direction visible without color. Use the glowing trace, plain centered month arrows, flow amounts, tappable budget row and two newest entries with a compact plus.
- The trace starts each month from zero and plots daily closing net. Carry flat days forward. For the current month, extend through today or the latest recorded day in the month if later. For completed months use every day. Show a single point on day one and a centered line for equal values. Include zero on a sign change.
- Drag to inspect a date and amount. Release returns to the live month figure. Tap pins or unpins a date. A month change clears inspection. Make daily values accessible through equivalent previous and next actions. Recent opens Activity, a row edits in place, and the plus opens Stream.
- Include each assigned entry once. Count entries dated before the month at the first displayed point and entries dated after it at the last. If only one point is visible, include both groups there. The chart must end at the monthly balance.
- Keep the resting chart clean. When a point includes entries from outside the month, show their original dates and signed amounts on inspection and make them available to TalkBack. For a December balance of $500 and a $45 purchase dated January 1 assigned to December, both the headline and final point show **$455**. Inspecting the point reveals “Includes −$45 from Jan 1”. Activity keeps January 1 as the purchase date.

### Activity and Stream editor

- A clipped violet planet sits above the month control. Group the list by actual date. Truncate long descriptions in the row and show them in full in the editor. Unassigned entries are neutral. A missing category on an expense shows Uncategorized. Keep the signed amount legible at the trailing edge.
- Show a single low-emphasis line below the month only when the [website’s duplicate count](../../django-expense-month/core/duplicate_transactions.py) is positive. For example, “2 possible duplicates · Review on web”. Open the selected month’s [authenticated month page](../../django-expense-month/templates/months/detail.html), where the review button opens the existing dialog. The browser may ask for login. Do not pass app tokens in a link. Return and refresh the count.
- The web groups entries by exact date, description, amount and account within one expense month. A group of three unresolved matches contributes two. Different merchant text or an omitted account can escape detection. Never block ordinary saves, auto-merge or silently subtract matches. Retrying a single request is a separate problem.
- Add and Edit share one bottom sheet. Start Add on Expense, focus amount and open the decimal keyboard. Edit opens with the saved values and a quiet keyboard. Use amount, description, category, optional account, date and one Save action. Keep Save reachable above the keyboard and scroll content on small displays. No separate note field.
- Accept positive amounts up to 99,999,999.99 with two fractional digits at most. Use the device’s separator. Require a trimmed description of 1–500 characters. Offer existing user-owned choices of the matching type, including income categories. Use up to six recent or frequent compatible shortcuts and a full picker. Preserve an existing unassigned type on unrelated edits. Never silently change income into an expense.
- Proposed date default is today for the current period and the last valid day of a past period. Display the chosen date. New or explicitly edited dates stay within the assigned month. Editing a legacy cross-month entry leaves its date alone unless explicitly changed. No month transfer in v1.
- Save a category change and the user’s merchant rule together using Django’s existing normalization. If both description and category change, propose learning the final saved description. Entry creation, an amount-only edit, clearing a category and deletion leave the learned rule untouched. On delete, name the original entry and amount. Keep cancels. Delete permanently removes it.
- On success, return to the original screen and preserve list position where possible. Update totals together. If an edited transaction leaves the current category, leave the user on the same category with its new result.

### Flyby Insights

- Open with the largest expense share. Until an explicit selection, recompute the leader as months change. Use a stable tie-break by name then ID. An explicit choice stays selected across month changes, even with zero spend. Use the largest again on a new session. If the selected category is deleted, return to the current leader.
- Show the category, share, amount and View entries beside its planet. Scroll the icons independently. Tapping one centers it and changes the planet. Fixed All opens a searchable picker with all expense categories and Uncategorized when relevant. A scroll gesture alone must not change selection.
- Spending split opens the full donut and a ranked, accessible list. Both lead to the same category entries. With no expenses there is no percentage denominator. Display “No spending” and keep navigation, Budgets and Goals reachable. For a deliberately selected empty category, preserve the planet and show zero. Avoid a misleading full donut.
- Budgets lists category limits, covered spending, remaining or overage, and a drill-down using budget dates. Keep spending-split and budget filters distinct even for the same Food category. When a user drills into a dated item from a different assignment, saving returns to the originating budget month.
- Goals shows all existing goals, ordered by deadline then name. Use the existing savings contribution and transfer calculation capped at target, debt payments since goal creation, and spending in the selected expense month. Avoid division by zero. Keep no-goals and no-spending states independent. Creation stays on the web.

## 3. Visual and motion specifications

### Launcher icon

Use [H · Violet Veil](nyx-icons/violet-veil.svg), inspired by the Housing planet in Insights. The moon sits above the planet on the left. A white glint marks the lower-left end of the tilted ring. Keep the artwork within the centered 66 dp safe circle of the 108 dp layers and let Android apply the launcher mask. The [themed version](nyx-icons/violet-veil.svg#themed) uses a transparent gap to separate the ring from the planet. Compare both treatments in the [icon gallery](nyx-icons/index.html).

### App screens

Keep the near-black canvas, glass highlights, faint full-width stars and restrained type. Use the [Stream source](stream-v1/stream-source.html) for component geometry and the [Flyby source](flyby-v1/flyby-source.html) for planet framing. The values below are measurements of a 354 × 748 reference, to be adapted to system insets, text size and available space.

| Element | Visual target | Native behavior |
| --- | --- | --- |
| Palette | Background #010205, lavender #BBA5FF, mint #64EFBC, coral #FF947B | Maintain contrast over moving art. Use signs and arrows with color. |
| Typography | Instrument Sans for figures and DM Sans for interface copy | Bundle licensed fonts and fallback glyphs. Align digits and handle long negatives, currency suffixes and larger text. |
| Balance trace | 162 units high with a bright center and soft glow | Cache geometry and gradients. Preserve the actual point at each day. Prevent curves from overshooting real extremes. |
| Activity | About 56 per row and 33 visible for the plus | At least 48 dp for interactive targets. Taller rows at large font sizes. |
| Planet framing | Art width 207% of scene width, center 94% across and 62% down, tilt −13° | Clip planet, rings and moon to their scene. Keep the 30-unit gap before the month control. Reflow text or reduce artwork before shrinking tap targets. |
| Categories | Glass label only on the selected icon. All stays visible. | Horizontally scroll long lists. Tie planet identity to category ID. Use the existing 24 material studies with stable variations for more categories. |
| Rolling amounts | Exit 230 ms, enter 305 ms, stagger 15 ms | Roll changed digits only. Fade on sign or width changes. Announce the final amount once. |
| Planet changes | Category exit 330 ms and entrance 480 ms. Month transition 620 ms with moon at 780 ms. | Direction follows the arrow. Interrupt an older transition on a newer selection. The selected period controls the result even if an earlier request finishes later. |
| Ambient motion | Slow moon orbit around 34 seconds, sparse twinkles, occasional 850 ms shooting star | Keep the trail away from the data line and touch marker. Stop ambient work when invisible or locked. |
| Sheet and chart | Sheet entrance 270 ms. Chart reveal 280 ms. | Respect Android animation scale. At zero, snap to final state, keep static planets and suppress decorative loops. |

Use layered planet, shadow, front and rear ring and moon artwork. Compare a cached raster scene with the reference on the real device before considering real-time 3D. Preload only the active and adjacent artwork. Keep decorative elements outside the accessibility tree. Use a short list of category amounts alongside the donut and meaningful names for unlabeled controls. [Compose graphics caching](https://developer.android.com/develop/ui/compose/graphics/draw/modifiers) · [Image memory](https://developer.android.com/develop/ui/compose/graphics/images/optimization) · [Motion scaling](https://developer.android.com/reference/kotlin/androidx/compose/ui/MotionDurationScale) · [Touch targets](https://developer.android.com/develop/ui/compose/accessibility/api-defaults)

## 4. Proposed implementation boundaries

**Build target.** One Kotlin app module and one activity, with a stable release package and separate debug identity. Target [Android 17, API 37](https://developer.android.com/about/versions/17/setup-sdk). Establish compatible stable Kotlin, Gradle, Android Gradle Plugin and JDK versions together at the first build. Pin them in a [version catalog](https://developer.android.com/build/dependencies). Align Compose libraries with its [stable BOM](https://developer.android.com/develop/ui/compose/bom). Avoid choosing an untested toolchain combination in this document.

| Area | Owner | Responsibility |
| --- | --- | --- |
| App shell | Compose, Navigation, lifecycle | Three top-level destinations, selected month, sheets, Back behavior and the privacy cover. |
| Design | Compose UI, Foundation, Canvas and animation | Shared text, glass, icons, motion, chart inspection and planet assets. Reuse accessible primitives with custom visuals. |
| Month | Shared ViewModel, immutable StateFlow | Latest valid snapshot, period selection, focused category and reload. Scoped to the signed-in account. |
| Editor | Separate editor state | Draft fields, expected version, validation, in-flight request, retry and confirmation. |
| Data | Repository, coroutines, Retrofit, OkHttp, Kotlin serialization | One in-memory snapshot, coordinated requests, locale-safe representation, error mapping and cancellation. |
| Access | AppAuth, AndroidX Biometric, Android Keystore | Browser return, renewal, privacy lock and revocation. Keep access tokens in memory. |
| Django | Versioned mobile views and small shared domain functions | Authorize each action, compute totals, check ownership, validate entries, apply merchant changes and record completed saves. |

Pass dependencies through constructors. Keep the financial database on the Django server. Avoid persistent HTTP responses, an offline ledger, offline mutation queues and additional servers. Share one set of financial rules with the website where semantics match. Keep the web forms, HTML responses and session protections working.

### Data flow

1. A tab requests a period. The shared repository reads or reloads the selected month. A request belongs to one account, one year-month and one request generation. Ignore results that no longer match.
2. A successful result replaces all three tabs’ data together. The UI derives formatting, ordering and visual states. Django computes monetary values, goal progress and duplicate counts.
3. A save sends one intended change. After Django confirms the write, reload the visible month. A reload failure must never turn into a second create. If a month changed on the web, a foreground refresh gets fresh values and leaves an open draft alone.
4. Show the current month even before an ExpenseMonth row exists. A read never creates it. Create it with the first valid entry in one operation. A month can have zero assigned entries and still contain budget activity from a differently assigned entry.

### Public interface

Use HTTPS under **/expense-tracker/api/mobile/v1/**. The [nginx configuration](../../django-expense-month/deploy/nginx/scorptech.ca) rejects PATCH and DELETE. Use explicit POST actions with the existing allowed methods. Verify the deployed prefix separately. Return JSON errors under this namespace, including authentication errors.

| Method and path | Request or response contract |
| --- | --- |
| GET months/current/ | Business date, current period, available month keys, nullable month ID, optional user label, and complete current snapshot. |
| GET months/{yyyy-mm}/ | The exact requested period, including empty periods. No fallback to another month. |
| GET choices/ | Owned accounts and existing categories with stable IDs, names and compatible direction. Reject stale or foreign IDs on write. |
| POST months/{yyyy-mm}/transactions/ | Required date, description, positive amount in hundredths and direction. Account and category may be null. |
| POST transactions/{id}/edit/ | Expected last-update value plus changed fields. Omission preserves the existing value. An explicit null clears an optional choice. |
| POST transactions/{id}/delete/ | Expected last-update value and operation key after named confirmation. |
| Successful mutation | Operation outcome, entry ID, resulting version if still present, and affected expense and budget periods. Return the same receipt on a matching retry. |

**Month snapshot.** Include the following sections in one consistent read. Keep HTTP data private to the authenticated owner. Do not send source CSV contents, credentials, arbitrary web links or unrelated accounts.

- **Identity** includes year-month, display label, server business date and available neighbors. Month navigation uses year-month, never the editable label.
- **Summary** includes income, expense total, net and daily closing balances with dates. Each adjusted point references the affected entry IDs so the phone can show their real dates and amounts. Django includes these entries in the closing balances exactly once. Android uses the references only for inspection. The last closing value must equal net to the cent. Include zero for an empty ledger and distinguish an absent budget.
- **Entries** carry stable ID, updated timestamp, assigned period, actual date, description, direction, amount, category and account references. Use the same row model for Recent and Activity. Include the website’s unresolved possible-duplicate count, without exposing review actions on the phone.
- **Spending** includes one amount per category, a distinct uncategorized bucket and a zero-safe total. Use compatible choices even when a selected category has no transactions.
- **Budgets** include category IDs, limits, covered spend and remaining, with totals computed on the same date basis. Provide entry IDs by category and the extra referenced rows assigned to other months. Keep those rows outside the current ledger. For a budget drill-down, resolve its IDs against both sets.
- **Goals** include ID, name, type, target, progress, period basis and optional deadline. Compute monthly spending using the selected period even though [the existing endpoint](../../django-expense-month/core/views_insights.py) starts from today. Disclose the chosen period in the UI.

**Precision.** Django models store two decimal places. Use signed 64-bit integer hundredths across the interface with a separate direction and a positive transaction magnitude. Convert each entry once before summing when building the snapshot. Compare exact values with saved rows, since [SQLite stores decimal values using REAL](https://docs.djangoproject.com/en/5.2/ref/databases/#decimal-handling). Test fractional totals and never use floored web cards as the oracle. Format using the phone’s region while retaining nonzero hundredths. A locale change cannot convert an amount or change the value of a draft.

**Scale.** Start with the complete month and measure response size, query count and time to first usable balance for an ordinary and the largest representative month. Keep queries independent of category count where possible. If list transfer dominates, serve aggregates and Recent together and page the ledger by date and ID with a common revision. Do not compute totals from a partial page.

### Failures and consistency

| Condition | Response |
| --- | --- |
| Invalid field or incompatible category | Highlight the field. Preserve the draft. Do not write the entry or change a merchant rule. |
| Expired access | Coordinate one refresh across tabs, then retry once. On rejected renewal, hide data and reauthorize. Restore only a same-user draft still in memory. |
| Forbidden or missing record | Refuse unauthorized access without leaking another owner’s data. For a missing entry, allow reload and never silently recreate it. |
| Stale timestamp | Show a short notice and Reload. Use an ownership- and timestamp-conditional database change. Avoid a merge workflow. |
| Repeated tap or timeout | Disable Save in flight. After an unknown result show Save unconfirmed. Retry the unchanged action with its original key. |
| Database contention or transient server failure | Keep the draft. Use bounded retries for reads. Resolve an uncertain write before accepting another intent. |
| Confirmed write, failed read | Show Saved and Reload totals. Repeat only the read. |
| Android ended the process | Reopen the current ledger and check it before re-entering an uncertain purchase. In-memory drafts cannot survive process death. |

For every write use a user-scoped unique operation key. Check the action, target and original payload against a completed receipt before checking for a missing or stale row. Reject different input under the same key. Commit the receipt, entry and any merchant change in [one database transaction](https://docs.djangoproject.com/en/5.2/topics/db/transactions/). Keep transactions short. SQLite [does not enforce row locks through select_for_update](https://docs.djangoproject.com/en/5.2/ref/databases/#queryset-select-for-update-not-supported). Test concurrent attempts against the real database engine and rely on a unique receipt plus conditional changes. [HTTP retry semantics](https://www.rfc-editor.org/rfc/rfc9110.html#section-9.2.2)

## 5. Identity, delivery and safety

**First connection.** Propose the system browser, AppAuth, and [Django OAuth Toolkit](https://django-oauth-toolkit.readthedocs.io/en/stable/). Use a public native client with Authorization Code, PKCE S256, an exact HTTPS redirect and validated state. No embedded web login or secret inside the APK. Scope access to the owner’s reads and individual mutations. Preserve web CSRF, CAPTCHA and rate limits. Keep tokens and request bodies out of logs, notifications and device backups. [Native OAuth](https://www.rfc-editor.org/rfc/rfc8252.html)

**Verify once.** [Enrollment middleware](../../django-expense-month/core/middleware.py) only establishes whether a 2FA device exists. The [remembered browser option](https://django-two-factor-auth.readthedocs.io/en/stable/configuration.html#remember-browser) can skip a code. For each new authorization, require successful authenticator or recovery-code verification tied to that attempt. Count the login challenge once. Recheck setup, cancellation and redirect behavior through the real proxy prefix. Keep browser and phone grants independent.

**Everyday access.** The five-minute app lock is confirmed. Use elapsed time including sleep. Before resuming, cover financial content and check the clock. At 4:59 an unlocked user returns directly. At 5:00 require Android biometrics or the device credential. Do not lock on a tab change or rotation. A canceled prompt keeps the screen covered. Suppress financial previews in Recents. Proposed cold-start behavior requires local unlock when resuming a saved grant. A completed fresh browser authorization may proceed directly. [Android unlock](https://developer.android.com/identity/sign-in/biometric-auth) · [Recents protection](https://developer.android.com/reference/android/app/Activity#setRecentsScreenshotEnabled(boolean))

**Session defaults for review.** Use a 15-minute access token in memory and rotate refresh tokens protected by an [Android Keystore](https://developer.android.com/privacy-and-security/keystore) key. Propose server-enforced expiry after about 30 days of inactivity. Verify expiry and replay behavior against the pinned [Toolkit release](https://django-oauth-toolkit.readthedocs.io/en/stable/settings.html). Keep a network failure distinct from rejected credentials. Provide sign-out and a way to disconnect a lost phone on the website. Clear local state on sign-out and invalidate the mobile grant on server revocation, password reset or 2FA reset. See [the session and retry design](architecture.md#app-unlock-and-proposed-session-policy-for-one-pixel).

### Release prerequisites identified in the repositories

| Evidence from source | Verify or address before live use |
| --- | --- |
| [Dockerfile](../../django-expense-month/Dockerfile), [requirements](../../django-expense-month/requirements-prod.txt) and [CI](../../django-expense-month/.github/workflows/deploy.yml) target older runtimes. | Inventory the running deployment first. If unchanged, stage Python 3.12 with patched Django 5.2 LTS and compatible dependencies. Align Docker, development, CI and type checks. Follow the [Django upgrade process](https://docs.djangoproject.com/en/5.2/howto/upgrade-version/) and test existing features before mobile changes. |
| The [host deployment notes](../../django-expense-month/readme.md) record concerns about the OS and nginx. The root route returns 404 in the checked-in proxy configuration. | Verify the current host separately. Keep the method policy. Publish the release certificate association at the exact host-root path /.well-known/assetlinks.json with HTTPS, JSON and no redirect. Match only the app’s specific callback path. Check browser cancellation and [Android verification](https://developer.android.com/training/app-links/verify-applinks). |
| The [backup script](../../django-expense-month/deploy/backup.sh) attaches the compressed SQLite archive to email. The proposed [token models](https://django-oauth-toolkit.readthedocs.io/en/stable/models.html) may store sensitive credentials in that database. | Check the actual backup path before real grants. Use protected, access-controlled backups and remove unprotected email delivery. Rehearse restoration in isolation and invalidate restored sessions and grants before reconnection. |
| The [deployment workflow](../../django-expense-month/.github/workflows/deploy.yml) deploys master and can continue after a backup failure. [Container startup](../../django-expense-month/entrypoint.sh) runs migrations. | Keep planning separate from deployment. During an authorized rollout run backend tests in addition to the [quality checks](../../django-expense-month/Makefile), verify the backup, pin compatible images and start with mobile writes disabled. |

These are repository observations. No running host, device, production data, private key or backup was inspected.

## 6. Milestones and evidence

The following sequence is for a later, explicitly authorized build. Use synthetic test records, an isolated staging account and a separate debug identity. Use the permanent release application ID `ca.scorptech.nyx` and retain the signing key securely before binding the production App Link. Keep signing and deployment outside the development test loop.

| ID | Depends on | Deliverable | Evidence needed to move on |
| --- | --- | --- | --- |
| D0 · Contract | Reviewed design | Agree on period rules, example outputs, API errors and permissions. Inventory runtime and backup workflow. | Reconcile the sample table and cross-month cases. Record staging, release identity and recovery requirements. |
| D1 · Baseline | D0 | New Android module, locked dependencies, deterministic preview data, three-tab shell, theme and privacy cover. In parallel, prepare isolated Django staging. | A clean debug build, lint and tests. Capture a Pixel 9 emulator screenshot of each tab. No real credentials. |
| D2 · First live read | D1 and safe staging | Signed test APK, verified browser return, fresh 2FA, local unlock and current-month read. | Real Pixel 9 completes login and shows a matching net to the cent. Confirm cancellation, denial to a different owner, 4:59, 5:00 and renewal. Stop here if the return link or access checks fail. |
| D3 · Balance and Activity | D2 | Month switching, chart inspection, budget summary, recent entries, grouped ledger and positive-only duplicate notice. | Swipe through year boundaries and empty months. Compare the terminal chart value, review link, long rows, locale changes, refresh and late network responses. |
| D4 · Flyby | D3 | Category selection, art, All, split, budget details and goals. | Verify largest initial category, zero selection across months, 100 categories, two month rules, no limits, overage, goals and reduced motion. |
| D5 · Writes | D3–D4 | Shared Stream sheet, account and category choices, validation, merchant learning, retry receipts and confirmed deletion. | Run the edit example, first add to a missing month, failed save, repeated request, stale edit, web CSV import and review. Compare the website and all tabs after each. |
| D6 · Release | D5 and production prerequisites | Signed private APK, data-safe update and rollback procedure. | Install and upgrade in place with the same release key. Verify links, revocation, privacy, accessibility, performance and an approved read-only production check before enabling writes. No Play publication. |

### Repeatable review pack

Record the build identity, Android version, viewport, font scale, test data and expected result. For screen milestones, pair the named journey with a fresh instrumented test result, a screenshot of the corresponding reference and an actual screenshot. Use synthetic values for any recording. Pair state assertions with images because a screenshot cannot prove a backend write.

| Journey | Pass condition |
| --- | --- |
| Month totals | Income 1,000, Food 125.25, savings transfer 100, uncategorized 4.75 and unassigned 50 produce five rows, 230 spent and 770 net. A sole Food limit of 200 leaves 74.75. |
| Cross-month | Assign a January 1 expense of 45 to December with a prior net of 500. Both the last point and headline show 455. Inspection shows January 1 and −45. Count it once in December’s ledger and split and once in January’s matching budget. Verify the equivalent earlier-date case, both ends together and a one-point chart. A stale response must never replace a newer month. |
| Duplicate review | Three exact matches produce two possible duplicates. A different account or description does not join that group. Completing review on the website hides the notice after refresh. |
| Interrupted edit | Drop the response after commit. Retry yields one entry and one merchant rule. A failed refresh after success offers read-only retry. Reusing a key with different data fails. |
| Editor and lock | Try a comma decimal, blank description, too many digits, day 29 in leap February, an unassigned row, and a month-crossing legacy date. Unlock after 5 minutes to the same in-memory draft. Another account can never see it. |
| Motion and accessibility | Inspect day one, flat and negative charts, long names and large amounts, enlarged type and TalkBack. Rapidly switch months and categories while data loads. Keep charts readable without motion. |
| Release and recovery | Verify fresh authorization, remembered browser, idle expiry, revocation, signed in-place upgrade, web continuity and rollback with newer transactions preserved. |

On a release-like physical Pixel build, record startup and frame timing for list scrolling, entering the sheet and changing planets. Review high-percentile [frame overruns](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-metrics) and memory pressure against simple static scenes before accepting animation cost. Test the [Android 17](https://developer.android.com/about/versions/17/behavior-changes-all) system behavior and the actual local install path. [Android’s verification guidance](https://developer.android.com/developer-verification/guides) covers developer installation through ADB.

**Rollback.** Disable mobile writes first. For an authorization failure, disable new grants and revoke affected grants. Keep web access available. Return web and worker to the last compatible pinned build after a schema check. Preserve post-release records. Use database restoration only under a separate recovery plan that reconciles subsequent activity. Verify a web sign-in, month read and import on staging before release.
