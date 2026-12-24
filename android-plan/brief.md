# Nyx · Android delivery brief

The official app name is **Nyx**. Use this exact spelling for the Android launcher label and wherever the app names itself. Stream and Flyby remain the names of the design references.

Interview in progress. Implementation and automation runs await explicit approval.

## Agreed scope

- Plan the Android client here and the server changes in the existing django-expense-month project together. Keep both sets of tasks here. Execute and commit changes separately within their owning repositories.
- Preserve the [domain rules](../CONTEXT.md), [design](../design/detailed-design.md) and [architecture proposal](../design/architecture.md). Confirmed decisions here take precedence over proposals.
- The phone retains one loaded month and the current draft in memory. On disconnection show the same user's selected month only while unlocked, label it out of date and offer Retry. Hide figures for a different month. Preserve the draft and require connectivity for Save. No durable ledger, draft storage or offline write queue.
- Make local Git commits for reviewed planning changes. Wait for the owner's GitHub URL and branch before linking origin or pushing. No release signing, deployment or production access during planning.
- Use the system browser, fresh 2FA per grant and a verified HTTPS return. Renew silently during regular use. End the grant after 30 inactive days. Keep the five-minute background lock, require local unlock on a cold return with saved authorization and hide all money and drafts until unlocked.
- Release application ID `ca.scorptech.expense`. Debug ID `ca.scorptech.expense.debug`. Use `ca.scorptech.expense.MainActivity` for both.
- Step one calendar month at a time, gaps included. Compute bounds over the phone’s current month, all owned expense months and relevant budget dates. Read the exact requested month. A first valid Add creates a missing month atomically. A ledger with no entries can still have budget spending.
- Use the phone’s local calendar for the opening month and Add default. Keep saved dates as calendar dates across time zones. This supersedes the server-selected current month in the original design.
- A profile button at the upper right of Balance opens an Account sheet with Sign out. Reserve a full 48 dp target beside or above the amount. The three destinations stay unchanged.
- Default Add to local today, the final calendar day in a past month or day one in a future month. Validate new and changed dates against the entry's assignment. Keep legacy dates on unrelated edits, even from budget detail.
- When changing both description and category on an existing entry, learn the final saved description. For an unconfirmed save or deletion, retry exactly the same intent and key. Never auto-replay on launch. Check Activity first after process loss.
