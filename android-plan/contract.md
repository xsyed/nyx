# Mobile v1 contract

The confirmed domain rules are in [CONTEXT](../CONTEXT.md). The [brief](brief.md) resolves differences with the original design. This contract describes work for the two repositories. No live service is assumed.

## Verifying v1

The [synthetic exchanges](fixtures/mobile-v1.json) travel with both projects. From the Android root run `python3 android-plan/checks/test_contract.py` with the Django checkout alongside this one, or pass the path to its `tests/fixtures/mobile-v1.json`. Change both copies in the same delivery step and review them together. The examples are test inputs and expected responses. Keep them out of production builds.

An existing empty month has a positive `month_id` and no entries. A missing month has `month_id: null` and no entries. Reading either leaves storage unchanged. January can still show 4500 of Food spending against its limits when the January 1 purchase belongs to December. Its ID resolves through `extra_budget_entries`. December closes at 45500 and keeps the purchase in Activity.

### Identities and responsibilities

| Role | Responsibility |
| --- | --- |
| Android maintainer | Keep synthetic data in `ca.scorptech.nyx.debug`. Reserve `ca.scorptech.nyx` for release. Both use `ca.scorptech.nyx.MainActivity`. |
| Staging operator | Register a separate public client, exact HTTPS callback and test certificate association on the isolated staging host. Use a separate test application identity and synthetic database. No debug or production credential belongs in staging. Record the actual registration during supervised staging setup. |
| Django maintainer | Enforce owner scope, separate read and mutation permissions, and verify the examples against server results. Keep mobile writes off until their own checks pass. |
| Project owner (rollback owner) | Authorize rollout and direct recovery. Disable writes first, stop grants and revoke affected authorizations for access faults. Preserve web access and intervening records. Check schema compatibility before reverting code. Rehearse protected restores in isolation before issuing grants. |

## Boundary

Use HTTPS under `/expense-tracker/api/mobile/v1/`. Keep Django paths relative to the proxy prefix. Require an active grant and scope for every request. Resolve every object through the authenticated owner, including choices, related rows and goals. Disable shared and persistent response caching. No CSV fields, tokens, arbitrary URLs or other users’ records in the snapshot.

| Request | Success |
| --- | --- |
| GET months/{yyyy-mm}/?today=YYYY-MM-DD | 200 MonthSnapshot for the exact key, even if no month record exists |
| GET choices/ | 200 owned accounts and categories including compatible income choices |
| POST months/{yyyy-mm}/transactions/ | 201 receipt for first or subsequent Add |
| POST transactions/{id}/edit/ | 200 receipt for changed fields |
| POST transactions/{id}/delete/ | 200 receipt for confirmed Delete |

Android sends its local date on each read for chart clipping, computes its initial key from that date and combines it with returned bounds. This replaces the proposed server-selected current route. Validate ISO dates. A client date never determines session expiry, authorization, ownership or database timestamps. At local midnight retain an explicit user selection. Refresh before showing updated daily data. Keep the recorded date and assignment immutable across time zone changes.

## Records

Wire fields use snake_case. IDs are positive Long values. Dates are ISO calendar dates, periods are YYYY-MM, and versions are opaque UTC timestamp strings with full stored precision. Amounts are signed Long hundredths, converted exactly per row from Decimal. Transaction magnitudes are positive. Derived totals can be negative. Use numeric integer JSON, never binary floating point money or formatted strings. A question mark marks an explicitly nullable field.

| Record | Required content |
| --- | --- |
| MonthSnapshot | owner_id, period, month_id?, label?, today, earliest_period, latest_period, summary, entries[], possible_duplicate_count, spending, budgets, extra_budget_entries[], goals[] |
| Summary | income_hundredths, expenses_hundredths, net_hundredths, daily[] |
| Day | date, closing_hundredths, adjusted_entry_ids[] referencing rows with original dates outside the expense month |
| Entry | id, version, assigned_period, date, description, direction (income, expense, unassigned), amount_hundredths, category?, account? |
| Category / Account | id and name. Category also carries direction and optional expense subtype, including savings_transfer. |
| Choices | accounts[], categories[]. Refresh for the editor and on stale selections. Retain compatible zero-spend expense categories for the Insights picker. |
| Spending | total_hundredths, categories[] for the selected owner's expense catalog, buckets[] of category?, amount_hundredths. A null category represents Uncategorized. |
| Budgets | allocated_hundredths, covered_hundredths, left_hundredths, lines[] of category, limit_hundredths, spent_hundredths, remaining_hundredths and entry_ids[] |
| Goal | id, name, kind (savings, spending, debt), target_hundredths, progress_hundredths, basis (month, to_date), period?, deadline? |
| Draft | In-memory only. Owner, origin route and scroll anchor, assigned period, original entry?, raw input and locale, parsed magnitude?, fields, touched fields, errors and pending operation? |
| Receipt | operation_key, action, entry_id, version? (null on delete), affected_periods[] including old and new budget periods and assignment |
| Error | code, field_errors? keyed by input name, retryable. No internal traces, financial values or owner information. |

## Consistency

- Build one consistent read. Sort ledger by actual date then ID descending. Bound navigation by actual expense month keys, covered budget dates and local today. Missing month means null ID and empty ledger. Keep available choices, limits and goals. A blank ledger alone cannot imply a zero budget, no goals or a failed load.
- Use the [design calculations](../design/detailed-design.md#1-decisions-that-determine-the-numbers). Carry closing net forward daily. Plot every day of past and future months. For the current month end on the later of today and the last in-month dated row. Clamp out-of-month entries to endpoints once, expose IDs for inspection and require the final point to equal net. Unassigned rows stay neutral.
- Resolve budget line IDs against the union of entries and extra_budget_entries. Extras are distinct rows from other assignments, excluded from this ledger and split. The budget predicate is expense direction, matching category and actual date in the period. Use current allocations, including unspent lines. Zero allocations never cause division. Preserve overage numerically and cap the drawn bar.
- Reuse Django duplicate_summary and goal_progress semantics. Savings sum contributions and matching transfers capped at target. Debt counts matching expenses from local goal creation date. Spending uses the selected assignment. Show the date basis. Never feed a floored web card or a partial page into totals.
- Scope app state to the verified owner and request generation. Ignore cancellations and late results that mismatch owner, period or generation. Clear private state on sign-out or account switch. Avoid restoring financial state through Android persistent saved-state mechanisms.

## Writes and recovery

Batch D prepares these operations inside the Django lab. Only tests supply synthetic write permission. The phone still has read-only access. For a code rollback, keep the receipt table intact. Reversing the receipt migration preserves the entries but loses the record of completed operations. Retrying an old request after that reversal could repeat a purchase.

- All writes require a random operation_key. Create accepts date, description, amount_hundredths, direction, category_id? and account_id?. Edit requires expected_version plus the changed fields only. Missing preserves a value and null clears a choice. Delete requires expected_version and the key. Never accept assignment changes through Edit.
- Trim descriptions to 1–500 characters. Accept 1 through 9,999,999,999 hundredths. Validate exact precision, a real date and owner-compatible choices. Reject new or changed dates outside the assigned month. Keep an unchanged cross-month date. New entries require expense or income. Preserve unassigned on unrelated edits. Display direction explicitly, clear an incompatible category on intentional direction changes and reject mismatched pairs on the server. Preserve source metadata.
- In one database transaction check a user-scoped unique receipt before row existence or version. Match the method, target and canonical body, excluding transport credentials. Replay its original status and receipt on identical input. Reject changed input with the same key. Use a conditional versioned change with ownership checks, explicit version advancement and affected-row verification. Handle concurrent SQLite writers and uniqueness races by re-reading a committed receipt or returning a retryable error. Never rely on row locks alone. Test a matched delete retry after the row disappears. Existing web bulk changes that bypass updated_at remain a known limitation.
- Create a missing month and label with the first valid entry only. For an existing entry's new non-null category, mark it manually categorized and apply the matching type. Learn the final description using normalize_merchant and MerchantRule in the same transaction. No rule change on Add, unrelated change, clear, Delete, rollback or retry.
- 400 invalid field or stale choice keeps the draft. Refresh choices if needed. 401 coordinates a single renewal and retries once with unchanged input. On rejection reauthorize. Restore an in-memory draft only after matching verified owner ID. 403 denies permission. 404 missing or foreign row discloses no other owner. 409 stale version offers Reload with explicit discard and no merge. Reject operation-key mismatch separately. 429, 5xx and connection failure use bounded reads. No silent retry of uncertain mutations.
- Disable repeated taps. Freeze an unconfirmed intent and display Save unconfirmed or Delete unconfirmed. Retry resends exactly that payload and key. A corrected submission after a definite rejection gets a new key. A confirmed mutation dismisses the sheet and refreshes the visible period as one snapshot. Keep list anchor and selected category where possible. On reload failure show Saved or Deleted plus Reload totals. Only repeat the read. Never recover a lost process by replaying a write.
