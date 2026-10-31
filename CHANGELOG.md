# Changelog - AutoLedger

All notable changes to the AutoLedger application will be documented in this file.
The format is based on [Keep a Changelog](https://keepachangelog.com/).

## [1.0.17] - 2026-10-31
- **🔧 Fixed**: Fixed unit test selector collision on Linux/CI environments (CatalogUiTest & ProgressReviewUiTest).
- **🛡️ Quality**: Isolated SQLite test databases (local-test.db) and restored time zone preference in test hooks.
- **🎨 UI/UX**: Validated UI/UX consistency across Material 3 design system, responsive layouts, display privacy, and localization.

## [1.0.16] - 2026-10-30
- **✨ Added**: App widgets for quick transaction balance and action buttons.
- **✨ Added**: MoMo, Vietcombank, and TPBank payment notification extraction and parsing.
- **🔧 Fixed**: Improved ledger UX, dashboard summary history, responsive controls, and notification filtering.
- **🔒 Security**: Room database encryption with SQLCipher, offline-first local storage, and privacy protection.
- **⚡ Performance**: Covering index for transactions and optimized background notification capture.
