# 22 · Edit and learn a category

D5 · Writes and recovery · Django

## Goal

Apply partial edits without overwriting a competing website change.

## Description

Implement Edit with a conditional timestamp update, changed fields only and atomic merchant learning. Keep import metadata and assignment intact.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Verify omitted versus null fields, manual classification and a legacy cross-month date. Return affected periods.
- [ ] Change description and category together. Import matching, unrelated and second-owner rows and check the learned rule. Test clearing and unrelated edits.
- [ ] Stale, missing, rejected, concurrent and repeated saves cannot overwrite a newer row or rule.

## Verification

- Django test `test_edit_and_rule_are_atomic`

## Dependencies

- [Add an entry atomically](21-create.md)
