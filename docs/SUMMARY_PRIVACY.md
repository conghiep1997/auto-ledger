# Shared income/expense card and privacy

Overview has two summary cards: net cash flow, and one shared income/expense card. The shared card uses two columns if the measured amount text fits; otherwise it uses two rows with a divider. Large font settings also select rows. Full amounts remain available without abbreviation or truncation.

Amounts are hidden by default when no visibility preference has been saved. Explicit show/hide choices persist across restart. Tap the eye on the net cash-flow card to change visibility.

Hiding applies to income, expenses, net cash flow, refunds, financial charts, recent transactions on Overview and planning amounts. Hiding only income would allow its value to be inferred from expenses and net cash flow.

This is a display privacy control, not an access lock. History, transaction details, account history and exported files can contain salary information. Use the existing optional app lock and screenshot protection in Settings when others may access the device. Existing saved visibility preferences are respected on upgrade.

Focused emulator verification covered chart hiding/revealing, long amounts at 1.8× font scale in a narrow window, chart/history navigation and manual-entry privacy flows (5 tests passed). Device log: `app/build/reports/device-acceptance/shared-summary-privacy.txt`.
