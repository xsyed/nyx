# Nyx · Proposed Android architecture

The [delivery brief](../android-plan/brief.md) and [mobile contract](../android-plan/contract.md) supersede proposals below. The phone now requests its local calendar month directly.

[Detailed design, milestones and acceptance checks](detailed-design.md) · [Domain terms](../CONTEXT.md)

**Visual direction is settled.** [Stream](stream-v1/Stream.html) is the combined reference. [Flyby](flyby-v1/Flyby.html) preserves the Insights framing. The user chose Kotlin, Jetpack Compose, live data, a signed local APK and the Pixel 9 running Android 17. The details below are proposals for review unless marked confirmed. No backend or app changes have been made.

## One month shared by three tabs

```text
Pixel 9
  Balance        Activity + Stream editor       Flyby Insights
      └──────────────────┬──────────────────────────┘
               MonthViewModel · StateFlow
            selected month + one current snapshot
                         │
           MonthRepository · Retrofit + OkHttp
                         │ HTTPS /expense-tracker/api/mobile/v1/
                         ▼
Django     Authenticated views → shared rules → existing SQLite
                                      ▲
Website    Month grid + CSV import ───┘
```

Use one Android app module. Separate screens, reusable design elements and networking by package. Use constructor injection. Keep the selected year-month and server data in a shared ViewModel. Keep scroll position, chart scrubbing and animation state local to each screen. The editor owns a separate draft so a refresh cannot replace what the user is typing. [Android architecture guidance](https://developer.android.com/topic/architecture/recommendations)

- **UI.** Use Compose with a custom theme, LazyColumn for the ledger and LazyRow for categories. Animate rolling amounts only after a confirmed refresh. Draw the trace and donut with Canvas. Bundle the planet artwork with the APK, animate the moon and highlight separately, and map category IDs to stable artwork. Check reduced motion, font scaling, touch targets and keyboard insets on the device. [Graphics](https://developer.android.com/develop/ui/compose/graphics/draw/overview) · [Lists](https://developer.android.com/develop/ui/compose/lists) · [Insets](https://developer.android.com/develop/ui/compose/system/insets-ui)
- **Data.** Use Kotlin coroutines, StateFlow, Retrofit, OkHttp and Kotlin serialization. Keep one selected month and up to two neighboring previews in memory while unlocked and visible, with no financial database, persistent HTTP cache or offline write queue on the phone. Follow the [brief](../android-plan/brief.md) for preview invalidation. Fetch on launch, month change, resume and pull to refresh. Cancel superseded requests and apply responses only for the active user, period and latest request. Changing tabs reuses the current result.
- **Server.** Add a small versioned JSON interface inside Django. Use shared Python functions for totals, validation and writes. Retain the website and existing database. Keep CSV, category management, new goals, forecasts and AI outside the mobile MVP.

## Proposed contract

The public routes below are relative to `/expense-tracker/api/mobile/v1/`. Keep Django's internal routes relative to its deployment prefix. Each query scopes month, transaction, account and category to the authenticated owner.

| Request | Result |
| --- | --- |
| GET months/current/ | Server-selected year-month, available months and current snapshot. Android chooses the display currency. |
| GET months/{yyyy-mm}/ | One consistent read of totals, end-of-day net amounts, entries, category spending, budget values and goal progress. Return the requested month even if empty. |
| GET choices/ | Existing accounts and categories with IDs and income or expense type. Load when the editor needs them. Refresh if a choice changed on the web. |
| POST months/{yyyy-mm}/transactions/ | Validate and add one entry. Create a missing month with the entry in the same transaction. |
| POST transactions/{id}/edit/ | Check ownership and the original updated_at value, then save only the changed fields together. |
| POST transactions/{id}/delete/ | Check ownership and the original updated_at value before permanently deleting the confirmed entry. |

The [checked-in proxy policy](../../django-expense-month/deploy/nginx/scorptech.ca) permits GET, HEAD and POST. Keep the existing policy. Test the public prefix and all mobile routes through nginx before rollout. The live configuration has not been inspected.

Start with the full selected month for this personal app. This gives all tabs a common set of numbers. Measure the largest imported month and login-to-balance time on the Pixel. If loading rows slows Balance, keep the complete aggregates and recent rows in the first response and page Activity by date and ID against the same revision.

### What happens after Save

A December grocery purchase in budgeted Food changes from $45.20 to $50.20. Android sends only `amount_hundredths = 5020` with the transaction ID, expected version and a unique operation key. Django checks ownership, validates the change and commits it once. Return the saved ID, resulting version and affected periods. Reload the selected month and publish it to all tabs together. The December example now has $2,545 in expenses, $1,655 monthly balance and $1,006 of the category allocations left. Preserve month and list position.

An expense outside budgeted categories affects spending and monthly balance only. A change to a budgeted transaction dated in another month can affect two periods. Return the affected expense month and old and new budget months. Reload other periods when selected.

### Interrupted saves and occasional web edits

This is a personal app. Keep conflict handling small. The higher priority is avoiding duplicate purchases when a connection fails.

| What happened | What Stream does |
| --- | --- |
| Save is in progress | Disable repeated taps. Keep the sheet open until Django confirms the write. |
| A field failed validation | Keep the draft and highlight the field. Allow a corrected submission. |
| The connection dropped after sending | Show “Save unconfirmed” with Retry. Send the identical request with the original operation key. Wait for a result before accepting a different edit to that entry. |
| The session expired | Hide the draft and sign in again. Restore it only for the same account while the process is alive. Reuse the same operation key for an unresolved save. |
| The write succeeded but refreshing totals failed | Show “Saved. Reload totals.” Retry only the read. |
| The same entry changed or disappeared on the website | Show “Entry changed on the web” or “Entry deleted” and offer Reload. Preserve the typed values until the user chooses to discard them. No merge screen. |

**Server guarantee.** Generate one random operation key per intended change. On Django, enforce uniqueness per user and key and compare the method, target and payload. Check for a completed operation before rechecking the row timestamp or applying merchant learning. Record the outcome, row change and learned rule in [one database transaction](https://docs.djangoproject.com/en/5.2/topics/db/transactions/). Return the previous outcome for an identical retry, then fetch current totals. Reject reuse with different input. This also covers a repeated delete after the row is gone. [Retry pattern](https://docs.stripe.com/api/idempotent_requests)

**Scope.** Use the [existing timestamp](../../django-expense-month/core/models.py) in a conditional update or delete. This catches ordinary web edits that advance the timestamp. Leave comprehensive bulk-edit versioning, syncing and conflict resolution out of this personal MVP. Keep drafts and pending requests in memory only. If Android ends the process, reload Activity before re-entering an uncertain purchase. Never replay a write automatically on launch.

## Data rules

| Case | Proposed behavior |
| --- | --- |
| Display currency (confirmed) | Follow the phone’s regional settings across Balance, Activity, Insights and the editor. Update symbols, grouping and separators when settings change. Stored amounts stay the same. No exchange-rate conversion or app currency picker. |
| Money values | Keep Django’s two decimal places. Represent values as integer hundredths in JSON and Kotlin Long, independent of currency formatting. Keep the amount positive and the type explicit. |
| Month (confirmed) | The assigned expense month determines the monthly balance, ledger and spending split. The transaction date determines the budget month. Keep the real date visible. Allow unchanged dates on partial edits. Require new or changed dates inside the selected month. |
| Daily chart (confirmed) | Django includes earlier entries at the first displayed point and later entries at the last. The final value equals monthly net. Return the affected entry IDs for inspection without adding their amounts again. A January 1 expense of 45 assigned to December brings both December’s chart and headline from 500 to 455. |
| Classification | An uncategorized expense still counts. Show it in the donut under Uncategorized. Unassigned rows appear neutrally in Activity and contribute to neither income nor expenses. Keep income categories separate from expenses. Preserve unchanged import metadata. |
| Budget left (confirmed) | Match web Insights. Sum current category allocations and subtract expenses in those categories dated in the selected calendar month. The separate overall monthly limit is excluded. With $600 allocated, $300 spent in covered categories and $100 elsewhere, $300 remains. Use the same numerator and denominator for the bar. |
| Possible duplicates (confirmed) | Save entries normally. Activity shows only positive unresolved counts from the website’s duplicate summary. Keep review on the website, with no automatic merging or exclusion from totals. |
| Goals | Read existing spending, savings and debt progress from Django. Mark the period each figure covers and distinguish a missing goal from zero progress. |
| Automatic merchant learning (confirmed) | Match the web editor. When a user sets or changes a category on an existing transaction, Django learns that category for future matching CSV imports. No extra prompt or toggle. |

### Currency display and editing

Use the [Android currency formatter](https://developer.android.com/reference/java/text/NumberFormat#getCurrencyInstance(java.util.Locale)) with the current device format locale. [Currency defaults](https://developer.android.com/reference/java/util/Currency#getDefaultFractionDigits()) vary. Preserve any nonzero hundredths even if the local currency usually displays whole units. If Android cannot resolve a currency, show the localized amount without guessing a symbol.

Test a switch from US to German regional settings with an entry worth 50.20. The display changes from $50.20 to 50,20 € and the API value stays 5020. Accept the local decimal separator. Preserve an active draft during a switch and verify that the next save still represents the same amount. Also test a region where the currency normally hides fractions.

### Merchant learning

If you change a Costco entry to Groceries in Stream, the next matching CSV import for your account uses Groceries. Other past entries stay as they were. Changing that merchant to another category later replaces the rule. Adding a transaction, editing only its amount or description, clearing a category or deleting a transaction leaves the saved rule alone.

Reuse Django’s [merchant matching](../../django-expense-month/core/merchant_utils.py) and [per-user rule](../../django-expense-month/core/models.py). When the category changes, validate ownership, apply the category’s transaction type and mark the entry as manually categorized. Save the entry and rule together. For a combined description and category edit, use the final saved description as the proposed matching input. A rejected or repeated save must leave newer rules intact.

Verify the next web import against a matching merchant, an unrelated merchant and a second user. Check that a failed save leaves both the transaction and its rule unchanged.

The [month model](../../django-expense-month/core/models.py) uses the assigned month. The [budget API](../../django-expense-month/core/views_insights.py) uses transaction dates for some totals. The [web summary](../../django-expense-month/core/views_months.py) floors amounts. Compare exact records to the mobile result, including mismatched dates. Review [category updates](../../django-expense-month/core/views_transactions.py), [CSV matching](../../django-expense-month/core/views_csv_mapper.py) and [goal calculations](../../django-expense-month/core/goal_progress.py) before sharing behavior.

## Sign-in and release readiness

1. **Verify the runtime.** The checked-in production [image](../../django-expense-month/Dockerfile) and [requirements](../../django-expense-month/requirements-prod.txt) specify Python 3.9 and Django 4.2. Both support periods have ended. Verify the live versions separately. If they match, test a supported combination such as Python 3.12 and the latest patched Django 5.2 LTS in staging before exposing new authentication endpoints. Check dependency compatibility, existing 2FA, imports, migrations, database backup and rollback. [Python lifecycle](https://devguide.python.org/versions/) · [Django lifecycle](https://www.djangoproject.com/download/) · [Compatibility](https://docs.djangoproject.com/en/5.2/faq/install/)
2. **Use the browser.** Propose AppAuth for Android and Django OAuth Toolkit with Authorization Code and PKCE. Require a verified two-factor session when issuing authorization. The existing [setup middleware](../../django-expense-month/core/middleware.py) checks device enrollment. Keep the web password and any client secret out of the APK. Validate state and the registered return URI. [Native OAuth](https://www.rfc-editor.org/rfc/rfc8252.html) · [AppAuth](https://github.com/openid/AppAuth-Android) · [Django OAuth Toolkit](https://django-oauth-toolkit.readthedocs.io/en/stable/)
3. **Verify the return path.** Choose a stable package ID and keep the release signing key backed up outside the repository. The repository’s nginx host root falls through to 404. Plan a narrow exception for `/.well-known/assetlinks.json` serving the release association directly over HTTPS. Limit the app link to the callback path. Verify on the signed, sideloaded build and confirm a later APK updates in place. [Android App Links](https://developer.android.com/training/app-links/configure-assetlinks) · [App signing](https://developer.android.com/studio/publish/app-signing)
4. **Limit access.** Restrict scope to reading the user's month and editing their entries. Use short-lived access tokens, rotate refresh tokens, and support revocation. Protect the refresh token with an Android Keystore-backed key. Exclude credentials from backups and redact logs. Keep web CSRF protection. Return JSON authentication errors to the phone. [OAuth security guidance](https://www.rfc-editor.org/rfc/rfc9700.html) · [Android Keystore](https://developer.android.com/privacy-and-security/keystore)

### App unlock and proposed session policy for one Pixel

**Confirmed local lock.** After five minutes away, require the [Android unlock prompt](https://developer.android.com/identity/sign-in/biometric-auth) before showing any financial data. Accept a supported strong biometric or the phone’s screen lock as fallback. While the app stays open, reading a screen for five minutes does not trigger a lock.

The checked-in [Django settings](../../django-expense-month/expense_month/settings.py) allow a [remembered browser](https://django-two-factor-auth.readthedocs.io/en/stable/configuration.html#remember-browser) for 30 days. Browser trust, browser session expiry and app unlock are separate. Keep the website settings unchanged. Server token lifetimes below remain proposals.

| Event | Experience |
| --- | --- |
| First connection or new phone authorization | Open the existing Django login in the system browser. Require a fresh authenticator or recovery code for the mobile grant, even if the browser is remembered. Bind that verification to the current authorization attempt. Return to the signed APK through its verified link. |
| Normal use | Use a 15-minute access token in memory. When needed, silently refresh it with a rotating refresh token protected by Android Keystore. Refresh only while the user needs data. |
| Return in under five minutes | Resume the existing unlocked session, including an in-memory draft, without a second prompt. A canceled or failed unlock always stays locked. |
| Return after five minutes or longer | Keep amounts and the draft hidden until local unlock succeeds. Offer another attempt after cancellation. Local unlock never renews a revoked server session. |
| Fresh launch after Android closed the process | The proposed default is to require local unlock if a saved session exists, since the prior unlock state is gone. A successful new browser authorization with 2FA can open Balance directly. |
| About 30 days without app use | Expire the mobile grant on the server and require browser authorization with fresh 2FA. Regular use extends the idle period. Verify this behavior against the installed toolkit version. |
| Network unavailable | Keep the session and offer Retry. Do not treat a timeout as a rejected credential or display a false zero balance. |
| Explicit sign-out or lost phone | Clear local tokens, drafts and financial state on sign-out. Revoke the grant on the server. If offline, explain that remote revocation is pending and provide a web account action to disconnect the phone. Invalidate mobile access on password or 2FA reset. Ordinary browser logout affects the browser session only. |

**Implementation notes.** A [verified Django session](https://django-two-factor-auth.readthedocs.io/en/stable/implementing.html) alone does not prove that a code was entered for this authorization. Add the fresh verification check at the grant boundary and retain the existing attempt limits. Use one shared refresh operation across all tabs. On an expired access token, refresh once and retry the request once. If renewal is rejected, require browser authorization. Treat a permission denial separately. If a refresh response is lost, avoid repeated use of a potentially rotated credential. Fall back to sign-in when recovery is uncertain. [OAuth refresh guidance](https://www.rfc-editor.org/rfc/rfc9700.html#section-4.14.2) · [Toolkit settings](https://django-oauth-toolkit.readthedocs.io/en/stable/settings.html#refresh-token-expire-seconds) · [Android unlock prompt](https://developer.android.com/identity/sign-in/biometric-auth)

**Local timing.** Measure time away with [elapsedRealtime](https://developer.android.com/reference/android/os/SystemClock#elapsedRealtime()), including device sleep. Check before revealing the previous screen. Avoid restarting the timer on rotation, tab switches or an unlock prompt. Keep financial details out of [Recents previews](https://developer.android.com/reference/android/app/Activity#setRecentsScreenshotEnabled(boolean)).

**Pixel checks.** Test returns at 4:59 and 5:00 with the editor open, phone sleep, rotation, unlock cancellation, device credential fallback and a cold launch. Test a remembered browser, rejected or canceled 2FA and a return from the authenticator. Simulate simultaneous requests at expiry, idle expiry, revocation and a failed refresh. Drop the response after a transaction commits. Retry and verify exactly one entry, one merchant update and consistent totals. Check that logging into a different account cannot expose or replay the prior draft.

## First proof to build after approval

Sign into staging from a signed Pixel APK, return through the verified link and show the exact current monthly balance. Reconcile it with the underlying web entries to the cent. Test rejected access to another user's data, token expiry, an empty month and a lost connection. Only then add the remaining views and writes. Test a repeated add after a lost response, a conflicting web edit, a confirmed deletion, a web CSV import followed by refresh, and the heaviest month on the device.
