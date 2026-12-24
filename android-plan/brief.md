# Expense Android delivery brief

Interview in progress. Implementation and automation runs await explicit approval.

## Agreed scope

- Plan the Android client here and the server changes in the existing django-expense-month project together. Keep both sets of tasks here. Execute and commit changes separately within their owning repositories.
- Preserve the [domain rules](../CONTEXT.md), [design](../design/detailed-design.md) and [architecture proposal](../design/architecture.md). Confirmed decisions here take precedence over proposals.
- The phone retains one loaded month and the current draft in memory. On disconnection show the same user's selected month only while unlocked, label it out of date and offer Retry. Hide figures for a different month. Preserve the draft and require connectivity for Save. No durable ledger, draft storage or offline write queue.
- Make local Git commits for reviewed planning changes. Wait for the owner's GitHub URL and branch before linking origin or pushing. No release signing, deployment or production access during planning.
- Use the system browser, fresh 2FA per grant and a verified HTTPS return. Renew silently during regular use. End the grant after 30 inactive days. Keep the five-minute background lock, require local unlock on a cold return with saved authorization and hide all money and drafts until unlocked.
- Release application ID `ca.scorptech.expense`. Debug ID `ca.scorptech.expense.debug`. Use `ca.scorptech.expense.MainActivity` for both.
- Step one calendar month at a time, gaps included. Compute bounds over the current business month, all owned expense months and relevant budget dates. Read the exact requested month. A first valid Add creates a missing month atomically. A ledger with no entries can still have budget spending.
