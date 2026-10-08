---
name: autoledger-verify
description: Build and verify AutoLedger on Windows with focused Gradle and Android tests, bounded logs and accurate evidence. Use for AutoLedger verification and build/test troubleshooting.
---

# AutoLedger verification

Run from the AutoLedger root. Reuse `scripts/verify.py`; it uses the workspace `.android-local` signing identity, `.gradle-local`, offline Gradle, merged stdout/stderr logs on disk and explicit instrumentation result validation. No additional Python packages are required. Read its implementation only when changing/debugging it.

## Select scope once

| Change | Verification |
| --- | --- |
| Documents/skills | Validate skill frontmatter/references and changed helper behavior; no Android rebuild |
| Logo/resources or minor layout | Debug build + lint; inspect affected screen/icon |
| Local logic | Relevant local tests, then required build/lint checks |
| Navigation/state/locale | Relevant UI tests incl. recreation/Back; full native suite once on stable changes when shared navigation is affected |
| Storage/parser/accounting/recovery | Relevant repository tests and migration/process checks; broaden to full suite for shared invariants |

For substantial project changes follow `CODEX_PROMPT.md` minimum `test lint assembleDebug`. Don't repeat a passing suite without a new change, failure or unresolved risk. Finish edits before launching checks; editing resources during lint caused a report-offset crash. Keep at most one Gradle build and one instrumentation run active. Device checks can overlap a stable local run after both APKs have finished building.

## Commands

```powershell
python scripts/verify.py local testDebugUnitTest --tests com.hipeteam.autoledger.SettingsRepositoryTest
python scripts/verify.py local test lint assembleDebug assembleDebugAndroidTest
python scripts/verify.py device --install --classes com.hipeteam.autoledger.NavigationUiTest
python scripts/verify.py device --install --full
python scripts/verify.py summary
```

Use `--dry-run` to inspect local/device commands. `--install` updates both APKs, never uninstalls. Signature mismatch: check workspace Android home and rebuild with the same key; don't delete app data to fix it. A device must already be connected; `--serial` chooses it.

The full device runner separates interrupted-restore preparation, force-stop/relaunch and assertion. Do not include `InterruptedRestoreProcessTest` in ordinary class batches. For recovery alone use `scripts/Verify-DeviceRegression.ps1 -ProcessRecoveryOnly`.

## Evidence and token control

- Full output stays under ignored `app/build/reports/verification/`. Read only the failure summary and matching log range; don't stream all Gradle tasks or instrumentation events.
- Windows PowerShell can treat harmless ADB stderr as terminating errors. The Python wrapper merges streams to a log and checks process exit plus anchored `OK (N tests)`; don't infer success from ADB exit alone.
- Inspect the exact failing test before changing production code. Update obsolete test selectors only when new product behavior is intended.
- `summary` reads existing XML/lint evidence; it does not execute tests. Label cached (`UP-TO-DATE`), filtered and historical results accurately. A focused run replaces the XML test count; don't call that a full-suite pass.
- Poll active jobs at useful intervals (about 20–30 seconds), give meaningful progress updates, and avoid repeated zero-output calls. Use saved paths/results to resume; don't reread all historical docs.
- Finish with changed behavior, real counts/status, log location and material limitations. Do not claim quantified token savings without measurement.
