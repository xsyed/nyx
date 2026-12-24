# Nebula v1

This is the selected design reference for the personal Pixel 9 expense app. Keep this version intact when trying new layouts. The user chose the violet palette and planet view. Month placement and the appearance of other planets remain open.

Open [Nebula.html](Nebula.html) in a browser. The [editable design](nebula-source.html) isolates the Nebula option from the original four designs. It retains the original rendering, sample data and interactions. These files contain no Django data, sign-in details or Android implementation. The sample resets on reload. Fonts and status icons may fall back when offline.

## Screen order

- The reference opens on **Insights** for review. The APK should open on **Balance**.
- **Balance** shows the monthly balance above a glowing daily line. Drag to inspect a day, release to restore the month. Under the chart, show incoming and outgoing totals, monthly budget remaining and two recent transactions. The small plus sits beside Recent.
- **Activity** lists signed amounts. Tap a row to edit or delete. Ask for confirmation before deleting.
- **Insights** separates Spending, Budgets and Goals. Start with one category and its share of all expenses. Use the category arrows, View entries and Spending split. Keep the selected month across tabs.
- In v1 the month arrows sit at the top. Keep native Android Back for dismissing detail or the editor. Only the three destinations belong in the bottom bar.

## Visual reference

The mockup is 354 CSS pixels wide with a 742 pixel minimum height. Translate proportions to the Pixel’s usable space. Allow for the camera, status bar, gesture inset, keyboard and scaled text.

| Element | Original treatment |
| --- | --- |
| Background and surface | #010205 and #10161F |
| Text and secondary text | #F7FBFF and #B0BBC9 |
| Accent and atmospheric light | #BBA5FF and #7759EF |
| Income and expense | #64EFBC ↙ plus sign and #FF947B ↗ minus sign |
| Type | DM Sans for controls, Instrument Sans for large figures. Use tabular numerals for changing amounts. |
| Planet | 57% of device width, ring tilted −22°, top-left light, 36 px centered percentage |
| Chart | 150 px high, 2.25 px line, violet glow, translucent fill, bright endpoint |
| Glass | One floating rail with 18 px side insets, 4 px inner padding, short rim highlights and soft tint |
| Motion | 150 ms ease-out with 3 px travel. Respect reduced motion and provide a high-contrast treatment. |

Use 48 dp minimum tap targets. Expose the month, category, exact amount and direction to TalkBack. The planet is decorative. Avoid distorting text, the data line or the touch coordinates with glass effects.

## Sample checks

December 2026 uses synthetic USD figures. The budget figures below describe this archived concept only. Use the [confirmed budget calculation](../detailed-design.md) for the Android app and follow Android’s regional settings for currency display.

- $4,200 income less $2,540 expenses gives $1,660 monthly balance. The separate $3,000 budget has $460 left.
- Housing $1,100, Other $580, Food $520 and Transport $340 sum to $2,540. Housing rounds to 43% of expenses. Transport exceeds its $300 limit by $40.
- Changing Groceries from $45.20 to $50.20 yields $1,655 balance and $455 budget remaining. A failed save keeps the draft available. A failed load shows a retry action. Only a confirmed empty month shows zero.

## Handoff

Use the reference to judge the Android design in Kotlin and Jetpack Compose. Validate typography, background contrast, chart inspection and system gestures on a Pixel 9 before treating it as final. The local design reference and the planning brief are independent of production data.
