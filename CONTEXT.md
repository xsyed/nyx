# Nyx · Monthly expense tracking

Nyx is the personal Android app that shares expense records with the website. The website handles imports and setup. Nyx shows monthly results and handles individual entries.

## Language

### Money and time

**Expense month**  
The year and month to which a transaction belongs, even if the date printed on the transaction falls outside that month.

**Transaction date**  
The calendar date recorded on an individual transaction.

**Today**
The phone’s local calendar date, used to open the current expense month and suggest a date for new entries.

**Budget month**  
The calendar month of the transaction date, used to compare spending with category budgets.

**Monthly balance**  
Income minus expenses assigned to the selected expense month, with no balance carried over from a previous month.  
_Avoid_ Account balance, available cash, budget left.

**Daily balance**  
The running total of income minus expenses assigned to the selected expense month. The first displayed day includes earlier entries, and the last displayed day includes later entries. The final daily balance always equals the monthly balance. Each transaction keeps its actual date.

**Monthly budget**  
The optional overall spending limit the user sets for a month.

**Category budget**  
A spending limit for one category, which can cover just part of the overall budget.

**Budget left**  
The sum of the user’s category budgets minus expenses in those budgeted categories for the period, matching the website’s Insights figure.

**Spending split**  
The breakdown of all expenses in the selected month by category, largest amount first, including a share for uncategorized expenses.

**Selected category**  
The part of the spending split being inspected, initially the largest by amount and then the user’s explicit choice across months.

### Entries and imports

**Transaction**  
One dated record of an amount and description in an expense month, shown as an “entry” in the app.

**Unassigned transaction**  
A transaction whose direction has yet to be classified as income or expense.

**Uncategorized expense**  
An expense with no category that still counts toward the spending total.

**Savings transfer**  
An expense in a category designated for savings that can also count toward a savings goal.

**Merchant rule**  
A user-specific association between a normalized description and a category for future imports.

**Possible duplicate**  
Two or more transactions in one expense month with the same date, description, amount and account that may represent the same purchase.

**Possible duplicate count**  
The number of extra entries in groups still awaiting website review, counting three matching entries as two possible duplicates.

### Access

**App unlock**  
The local identity check that protects financial details after five minutes away from the app.

**Phone authorization**  
Permission from the signed-in user for the phone to access that user’s expense records.

**Draft**
An unsaved entry or edit that stays available during a connection loss while the app process lives.

**Unconfirmed change**
A save or deletion sent to the website whose outcome the phone has yet to receive.

## Relationships

- Each **Transaction** belongs to one **Expense month** and has at most one category and one account.
- Travel changes **Today**. Saved **Transaction dates** and assigned **Expense months** stay fixed.
- New or deliberately changed **Transaction dates** must fall in the assigned **Expense month**. An existing exception survives unrelated edits. Suggest **Today** this month, the last day for past months and the first day for future months.
- **Expense month** determines Activity, **Monthly balance** and **Spending split**. **Budget month** determines which expenses reduce each **Category budget**.
- A month can have many **Transactions**, including none classified as expenses.
- Month navigation includes gaps between the earliest relevant period, the current month and the latest relevant period. Viewing a missing **Expense month** creates nothing. Saving the first entry creates the month and **Transaction** together.
- An **Unassigned transaction** is visible in Activity and excluded from both **Monthly balance** and **Spending split** until classified.
- An **Uncategorized expense** reduces **Monthly balance** and contributes to **Spending split**.
- Spending outside categories with a **Category budget** leaves **Budget left** unchanged.
- A **Selected category** can have zero spending in another month. An explicit choice remains selected when that happens.
- Setting or changing the category on an existing **Transaction** teaches the user’s **Merchant rule** for the final saved description, including when the description changes in the same save. Earlier transactions retain their own categories. Adding, clearing a category, changing only the description or amount, and deleting leave rules alone.
- Activity shows the **Possible duplicate count** only when it is positive. Review happens on the website. Each record counts toward its usual totals until the user changes it.
- One **Phone authorization** can span many **App unlocks**.
- Each new **Phone authorization** requires a fresh authenticator or recovery code, even in a remembered browser. Regular use renews access until sign-out, revocation or 30 days of inactivity.
- A saved **Phone authorization** requires **App unlock** after a process restart. Fresh browser verification opens Balance directly.
- While offline, the unlocked app can show the selected **Expense month** as out of date if it has already loaded and keep a **Draft** for the same user. A save needs a connection.
- Retry repeats the same **Unconfirmed change** once per tap without creating a second entry or deletion. A new launch never sends it again. Check Activity before re-entering it.

## Example dialogue

> **Developer** “If I receive 1,000 and spend 230 this month, what should the main number show?”
>
> **Owner** “The monthly balance is 770. I want to see my budget separately.”
>
> **Developer** “If my monthly budget is 1,000, my category budgets add up to 600, and I spend 300 in those categories and 100 elsewhere, how much is left?”
>
> **Owner** “Show 300 left, the same as web Insights. All 400 still counts toward the monthly balance.”

## Flagged ambiguities

- “Balance” means the net of one expense month. The account names used on purchases do not establish how much cash is in those accounts.
- “Unassigned” concerns the transaction’s direction. “Uncategorized” concerns its category.
- A named category with no dedicated icon is still a category. Its expenses keep their own share of the **Spending split**.
- A repeated save attempt represents one action. A later bank import is a separate record and may produce a **Possible duplicate**. The app never merges records automatically.
- “Budget left” is resolved in favor of category allocations. The separate **Monthly budget** is not the starting amount for this calculation.
- A January 1 expense of 45 assigned to December reduces the December closing balance from 500 to 455. It appears in December’s Activity and spending split. Inspecting the last point shows the January 1 date. If its category has a limit, it reduces January’s budget.
