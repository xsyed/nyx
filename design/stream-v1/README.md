# Stream v1 · Selected design

[Open Stream](Stream.html) · [Editable source](stream-source.html) · [Original Flyby reference](../flyby-v1/Flyby.html)

This is the approved Activity screen and transaction editor. It supersedes the placeholders in Flyby. Stream includes all three tabs and opens on Activity for review. The signed Android app should open on Balance.

The [detailed design](../detailed-design.md) supersedes the sample calculations. In December, the four budgeted categories account for $1,989 of $2,540 spent. The correct Budget row shows $1,011 left on $3,000 allocated. The original preview subtracts all expenses and shows $460. Preserve the styling and use the confirmed web Insights calculation in Android. Show the web review count in Activity only for unresolved possible duplicates.

| Screen | Keep |
| --- | --- |
| Balance | Monthly net first, rolling figures, glowing daily trace, faint stars, month arrows, cash flows, budget, recent entries and a small plus. |
| Activity | Violet Saturn above the month controls, newest first, day headings, category icons, mint income ↙ and coral expenses ↗, a small plus at the top right. |
| Add and edit | One glass bottom sheet over a dimmed list, Expense or Income, amount, description, quick categories, full category list, optional account, date and one Save action. |
| Delete | The trash icon appears during editing. Confirmation names the original entry and amount. Keep cancels. |
| Insights | Final Flyby placement, category planets, horizontal icons and fixed All button, spending split, budgets and goals. |
| Navigation | Balance, Activity and Insights share one month. Keep the glass dock free of actions. |

Use the preview menu to see empty and failed loads, failed saves and delete confirmation. Changes are simulated in memory with October–December 2026 sample data. The app will use the Android keyboard and live Django values. Preview fonts and icons may require a connection.

The phone mockup uses a 354 × 748 reference frame. Scale it to system insets and font size, keep touch targets at least 48 dp, and keep dates and amounts clear of artwork. Pause background motion when hidden and respect reduced motion. All controls outside the phone are for review only.
