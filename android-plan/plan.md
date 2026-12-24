# Delivery plan

Read the [brief](brief.md), [contract](contract.md), [test strategy](testing.md) and [Pixel-9 workflow](automation.md) before using the tasks. The numbered sequence refines the [original milestones](../design/detailed-design.md#6-milestones-and-evidence). Each checklist owns one deliverable. Dependencies identify the minimum prior work for independent testing.

**Android** means supervised client work. **Django** runs in its own checkout. **Joint** covers both sides and device or operator evidence. **Loop** means a source-only Android task eligible for a reviewed local batch. Only Loop tasks appear in the disabled [queue](queue.json).

Tasks 01 and 02 passed. Task 03 is partial. Tasks 11–19 and 24–27 passed in [three synthetic Android batches](brief.md#completed-synthetic-android-batches). Tasks 24–27 used simulated writes. The disabled queue retains their verification definitions. Never treat task order as approval. Use the launch limit and exact reviewed queue subset described in the workflow.

**Batch D.** The owner approved preparing 20 → 21 → 22 → 23 in the separate Django lab before the physical checks in 10. The fifth step rehearses the shared examples and read-only boundary from 28. Use only internal service calls against disposable synthetic databases. Keep the phone grant read-only and reject mobile writes. Task 10 is still required before connecting writes. The device, proxy and operational checks in 28 remain separate.

**[Batch E](batch-e.md).** The owner approved read-only Android integration before task 10 in five supervised steps. Only synthetic data and the dedicated emulator are authorized. The live gates remain open.

## D0 · Contract

| Task | Owner | Depends on |
| --- | --- | --- |
| [01 · Confirm wire examples](tasks/01-contract-examples.md) | Joint | None |

## D1 · Baseline and staging

| Task | Owner | Depends on |
| --- | --- | --- |
| [02 · Build the synthetic Android baseline](tasks/02-android-baseline.md) | Android | 1 |
| [03 · Prepare isolated Django staging](tasks/03-staging-runtime.md) | Django | 1 |

## D2 · First live read

| Task | Owner | Depends on |
| --- | --- | --- |
| [04 · Authorize and disconnect a phone](tasks/04-phone-grants.md) | Django | 3 |
| [05 · Compute exact monthly results](tasks/05-month-arithmetic.md) | Django | 1 |
| [06 · Resolve budget dates, goals and duplicates](tasks/06-budget-goal-data.md) | Django | 5 |
| [07 · Serve exact periods and choices](tasks/07-month-api.md) | Django | 4, 6 |
| [08 · Connect the signed staging client](tasks/08-phone-session.md) | Android | 2, 4 |
| [09 · Read a live staging balance](tasks/09-balance-read.md) | Android | 7, 8 |
| [10 · Verify sign-in through Balance](tasks/10-first-proof.md) | Joint | 9 |

## D3 · Shared state, Balance and Activity

| Task | Owner | Depends on |
| --- | --- | --- |
| [11 · Coordinate month and refresh state](tasks/11-month-state.md) | Loop | 10 |
| [12 · Localize money without changing value](tasks/12-money-format.md) | Loop | 10 |
| [13 · Finish the shared shell](tasks/13-shell-navigation.md) | Loop | 11, 12 |
| [14 · Inspect daily balances](tasks/14-balance-trace.md) | Loop | 13 |
| [15 · Show Activity and recent entries](tasks/15-activity.md) | Loop | 13 |

## D4 · Insights

| Task | Owner | Depends on |
| --- | --- | --- |
| [16 · Explore category planets](tasks/16-insights-picker.md) | Loop | 13 |
| [17 · Drill into spending](tasks/17-spending-detail.md) | Loop | 15, 16 |
| [18 · Inspect category budgets](tasks/18-budget-detail.md) | Loop | 15, 16 |
| [19 · Display existing goals](tasks/19-goals.md) | Loop | 16 |

## D5 · Writes and recovery

| Task | Owner | Depends on |
| --- | --- | --- |
| [20 · Protect writes against repetition](tasks/20-receipts.md) | Django | 01 for isolated preparation, 10 for integration |
| [21 · Add an entry atomically](tasks/21-create.md) | Django | 20 |
| [22 · Edit and learn a category](tasks/22-edit.md) | Django | 21 |
| [23 · Delete one confirmed entry](tasks/23-delete.md) | Django | 20 |
| [24 · Open, validate and dismiss the editor](tasks/24-editor.md) | Loop | 14, 17, 18, 19 |
| [25 · Save and recover an entry](tasks/25-save.md) | Loop | 24, 21, 22 |
| [26 · Confirm and recover deletion](tasks/26-confirm-delete.md) | Loop | 23, 25 |

## D6 · Regression and private release

| Task | Owner | Depends on |
| --- | --- | --- |
| [27 · Replay the complete synthetic journey](tasks/27-regression.md) | Loop | 26 |
| [28 · Rehearse website and phone together](tasks/28-joint-rehearsal.md) | Joint | 10, 20–23, 27 for live rehearsal |
| [29 · Verify a private APK update](tasks/29-private-release.md) | Joint | 28 |

## Coverage of the original design

| Requirement group | Primary tasks |
| --- | --- |
| Domain, periods, examples and data ownership | 01, 05–07 |
| Runtime, grant, privacy, session and first read | 03–04, 08–10 |
| Android toolchain, fixture, visual foundation and navigation | 02, 11–13 |
| Balance, trace, ledger, duplicate notice and website return | 14–15 |
| Planet selection, split, budget dates and goal periods | 16–19 |
| Atomic retry, validation, merchant learning and deletion | 20–23 |
| Stream forms, conflicts, origin and recovery | 24–26 |
| Accessibility, performance, integration, release, update and rollback | 27–29 |

Visual references are the original [Stream and Flyby states](../design/references/README.md). The [original motion table](../design/detailed-design.md#3-visual-and-motion-specifications) applies to 13–19 and 24–27. The [recovery matrix](../design/architecture.md#interrupted-saves-and-occasional-web-edits) applies to 20–26. Full server and Android regression checks are shared gates, not additional feature tasks.
