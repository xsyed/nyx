# 25 · Save and recover an entry

D5 · Writes and recovery · Loop

## Goal

Handle successful and uncertain saves across every screen.

## Description

Implement typed Add and Edit requests, immutable pending operations, owner-bound restoration and a single visible refresh. Use a deterministic mock service in the loop.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Edit Groceries to 50.20. Assert all changed December values, Food share, final trace and list anchor. Add the first entry of an empty month.
- [ ] Simulate double taps, connection loss after commit, field rejection, changed web row and failed refresh. Assert retry key reuse or a read-only retry as appropriate.
- [ ] Test changed account after reauthorization, offline draft and process death. Keep an originating budget month and an emptied category selected.

## Verification

- JVM test `unconfirmedSaveReusesOriginalKey`
- Instrumented journey `saveRetryAndRefreshAllTabs`
- [Visual review guide](../../design/references/README.md) · [edit](../../design/references/edit.png) · [save-error](../../design/references/save-error.png)

## Dependencies

- [Open, validate and dismiss the editor](24-editor.md)
- [Add an entry atomically](21-create.md)
- [Edit and learn a category](22-edit.md)
