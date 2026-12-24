# 26 · Confirm and recover deletion

D5 · Writes and recovery · Loop

## Goal

Make deletion explicit and preserve the user’s place.

## Description

Show the saved description and original amount before deletion. Use the pending-operation policy and keep the prompt accessible.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Change the unsaved amount, open trash and choose Keep. Confirm no request was sent and the draft remains.
- [ ] Confirm Delete, lose the response, retry once and observe one removal. Verify the same originating view and refreshed values.
- [ ] Handle stale deletion, missing entry and read failure without re-creating the entry.

## Verification

- JVM test `deleteUsesSavedVersion`
- Instrumented journey `keepThenConfirmDelete`
- [Visual review guide](../../design/references/README.md) · [delete](../../design/references/delete.png)

## Dependencies

- [Delete one confirmed entry](23-delete.md)
- [Save and recover an entry](25-save.md)
