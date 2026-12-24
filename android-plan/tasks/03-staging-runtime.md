# 03 · Prepare isolated Django staging

D1 · Baseline and staging · Django

## Goal

Verify a safe runtime and a recovery path before issuing grants.

## Description

Inventory authorized host versions, nginx, CI, database, backups and deployment triggers. Plan an isolated HTTPS host and a synthetic database. Align supported runtimes across development, Docker, CI and type checks. Evaluate patched Django 5.2 LTS and Python 3.12 against dependencies.

Use the [brief](../brief.md), [contract](../contract.md) and [test scenarios](../testing.md).

## Acceptance Criteria

- [ ] Record versions and evidence of isolation from production. Run migrations, existing imports, login and 2FA tests.
- [ ] Demonstrate a protected backup and isolated restore without emailed credentials. Invalidate restored grants before use.
- [ ] Validate rollback, proxy prefix and permitted methods. Block deployment on failed backup or tests. Keep writes disabled.

## Verification

- Django test `test_staging_web_continuity`

## Dependencies

- [Confirm wire examples](01-contract-examples.md)
