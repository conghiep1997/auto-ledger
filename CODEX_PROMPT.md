# Codex Execution Prompt — AutoLedger

Work in this repository:

`C:\Projects\Apps\AutoLedger`

The implementation specification is:

`AUTOLEDGER_IMPLEMENTATION_PLAN.md`

Your task is to **implement the project according to that plan**, not merely review or rewrite the plan.

## Instructions

1. Read `AUTOLEDGER_IMPLEMENTATION_PLAN.md` completely before making changes.
2. Inspect the existing Android project and current Gradle configuration.
3. Implement the plan phase-by-phase, preserving a clean, maintainable Kotlin/Jetpack Compose architecture.
4. Continue through all phases that are not blocked by missing real notification samples.
5. Do not wait for confirmation after every phase. Make reasonable implementation decisions that are consistent with the plan.
6. Do not invent TPBank, VIB, or MoMo notification formats or claim their parsers are production-ready without real samples.
7. Build the full notification capture/debug infrastructure first so real notification samples can be collected later.
8. Keep raw notifications in Room before attempting parsing.
9. Implement source-specific parser interfaces and placeholders for TPBank, VIB, and MoMo, but keep source-specific parsing conservative until fixtures are provided.
10. Do not add a backend, SMS permissions, AccessibilityService, bank credentials, screen scraping, OCR, cloud sync, analytics, or AI APIs.
11. Use integer monetary values, not floating point.
12. Add tests for all generic logic that can be tested without real bank notification samples.
13. After substantial changes, run the relevant Gradle tests/build tasks and fix errors.
14. Before finishing, run at minimum:

```bash
gradlew test
gradlew lint
gradlew assembleDebug
```

Use the Windows equivalent (`gradlew.bat`) when appropriate.

15. If a task is impossible only because real notification formats are missing, do not stop the whole implementation. Complete everything else and document that exact blocker.
16. Do not fabricate test results.
17. Do not leave unnecessary generated reports, duplicate files, dead code, or unused dependencies.
18. Update README/documentation so it accurately reflects what is implemented and what remains blocked.

Section 28 of the plan is the binding local-first contract and resolves earlier optional wording. Preserve the existing package/minSdk baseline. Source parser phases are sample-dependent branches; continue the generic pipeline and UI while awaiting samples.

## Expected implementation order

Follow the phases in `AUTOLEDGER_IMPLEMENTATION_PLAN.md`, approximately:

- bootstrap/verify project
- notification capture
- raw notification persistence
- debug notification inbox
- parser infrastructure
- TPBank/VIB/MoMo parser placeholders
- transaction normalization/persistence
- deduplication
- transaction list/detail/edit
- categories and rules
- dashboard
- internal transfer matching
- export/backup
- privacy/security hardening
- tests
- documentation
- cleanup

Do not skip foundational layers just to create UI quickly.

## Completion report

When implementation is finished, provide a concise report containing:

- what was implemented
- important files/modules created or changed
- build/test/lint commands executed and their real results
- what remains blocked by missing TPBank/VIB/MoMo notification samples
- any remaining technical risks or limitations

The primary goal is a **working Android MVP foundation**, ready for real TPBank/VIB/MoMo notification samples to be plugged into parser fixtures later.
