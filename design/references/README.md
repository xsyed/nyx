# Pixel review references

These are captures of the supplied HTML with reduced motion in Chrome. The phone frame is 354 × 748 CSS pixels. The browser focus outlines, simulated system bars and keyboard-free Add state are preview artifacts. The references are for visual review. Use the native Android keyboard, system bars and insets. Preserve tap targets of at least 48 dp.

| Files | How to reach the state |
| --- | --- |
| activity, balance | [Stream](../stream-v1/Stream.html) at launch and after choosing Balance |
| add, edit, delete | Activity plus, Groceries, then the trash icon |
| empty, load-error, save-error | Stream preview menu, including Metro pass changed to 33.00 |
| travel, housing, all | Insights, select Housing or open All from Travel |
| split, detail, budgets, goals | Spending split, Travel entries, Budgets and Goals from Insights |
| flyby | [Flyby](../flyby-v1/Flyby.html) at launch for the original Insights framing |

## Intentional differences

- Open Balance after sign-in. Open Insights on Housing for December. Travel is an explicit choice.
- [Expected numbers](../../android-plan/fixtures/stream.json) override illustrative text and progress bars. Both Budget views must show 1,989 of 3,000 used (66.3%) with 1,011 left. The separate overall budget and spending outside allocated categories do not enter the calculation.
- Keep the dock clear of the scrollable list. The split preview extends below the frame. The native list must let the final row scroll fully above the dock. Preserve the gap between the planet and month controls.
- The preview models income as a category and displays a single goal. Android supports separate directions, compatible income categories, unassigned rows, uncategorized expenses and all existing goals.
- Account, authentication, privacy, duplicate review and cross-month cases lack dedicated mockups. Test these with assertions and human review. Do not substitute an unrelated reference for a new screen.
