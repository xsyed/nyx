# 24 · Open, validate and dismiss the editor

D5 · Writes and recovery · Loop

## Goal

Keep a Stream draft separate from refreshed data.

## Description

Wire both plus buttons, empty Add and row edits to one scrollable sheet. Use native keyboard insets, real date controls, compatible shortcuts and a complete chooser.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Open Add with amount focus and Edit with keyboard closed. Check defaults for current, past, future and leap months.
- [ ] Try invalid fields, income categories, optional account, unassigned edits, legacy dates and changed type. Verify Save stays reachable.
- [ ] Refresh, rotate and lock with a draft. Cancel dismissal, then confirm discard. Test Back ordering and return to the origin.

## Verification

- JVM test `editorValidatesOnlyChangedDate`
- Instrumented journey `openValidateAndProtectDraft`
- [Visual review guide](../../design/references/README.md) · [add](../../design/references/add.png) · [edit](../../design/references/edit.png)

## Dependencies

- [Inspect daily balances](14-balance-trace.md)
- [Drill into spending](17-spending-detail.md)
- [Inspect category budgets](18-budget-detail.md)
- [Display existing goals](19-goals.md)
