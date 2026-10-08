# Review and reusable skills — 2026-10-08

Scope: recent navigation, shared summary/privacy, planning formatting, launcher generation and verification tooling. This is a source review: the repository has no commit baseline and most project files are untracked. It is not a full application/security audit.

## Findings addressed

1. **P2 — Planning bypassed localization helpers.** Budget spending/limit/remaining and recurring amounts interpolated raw integers plus `VND`; category headings used stored names. English could retain Vietnamese built-in category labels, and large amounts lacked grouping. `PlanningScreen.kt` now uses `money()` and `categoryLabel()`, preserving custom labels and existing amount hiding.
2. **P2 — Account review had duplicate Back actions.** `AccountsScreen.kt` rendered its own Back above `NotificationReviewScreen`, whose Back performs the same transition. The account wrapper now omits its Back only while review owns it; Android Back still unwinds review → account history → accounts → Settings.

## Design observation

Plans and Overview still share the report range: entering Plans selects Month, and changing the planning month changes the Overview period. This is documented current behavior, not data corruption. Independent month selection would be a separate product change; this review does not silently change that contract.

## Workflow corrections

- Earlier resource edits overlapped lint and caused report-offset failures. Finish the edit batch before build/lint; don't run competing builds.
- Moving settings broke tests that tried to act on uncomposed LazyColumn children. Scroll the container to the target; distinguish outdated tests from production failures.
- Duplicate headings caused locale tests to match two nodes. Keep one heading owner; don't weaken assertions to pick an arbitrary match.
- Native Windows stderr and APK signing-home differences caused avoidable retries. The new `scripts/verify.py` fixes the environment, stores merged logs on disk, validates instrumentation results and keeps summaries small.
- Avoid full native reruns for every small formatting adjustment. Select checks by affected behavior, and stop once those checks pass unless a new risk or failure appears.

## Skills

Source packages: `skills/autoledger-ui-review/` and `skills/autoledger-verify/`. Both use automatic discovery metadata and concise, project-specific instructions. Root `AGENTS.md` routes to the local copies without loading both for every task. Installed copies can be invoked as `$autoledger-ui-review` and `$autoledger-verify`.

Manual routing checks: a logo-only change selects resource build/lint and visual inspection; a navigation change includes destinations, Back, recreation, locale and affected tests; a device failure reads bounded log excerpts before altering code. No universal requirement to run every test after documentation changes was added.

Token reduction is structural: fewer repeated file reads, bounded logs, reusable commands and narrower reruns. No percentage saving was measured.

## Verification

- Both skills passed the skill-creator frontmatter/scaffold validator.
- `python scripts/verify.py local test lint assembleDebug assembleDebugAndroidTest`: successful; 192 tests, 0 failures/errors/skips; lint 0 errors, 1 existing warning. Detailed log under `app/build/reports/verification/`.
- Helper dry runs validated command selection and workspace Android home.
- Targeted installed-device run: PlanningUiTest, NavigationUiTest, LearnedFeaturesUiTest and AppLanguageUiTest passed (5 tests). Full native regression was not repeated for these small presentation changes; the earlier 108-test run remains historical.
- Six verifier tests passed: native diagnostic stderr, bounded output with complete disk logs, zero-exit instrumentation failure, contradictory success/failure output, nonzero exit preservation, zero-test rejection and dry-run side-effect prevention (combined cases).
- The helper tests initially encountered Windows sandbox denial in the OS temporary directory; the authorized rerun outside the sandbox passed. This was an environment failure, not suppressed as a test pass.
- Both packages installed under `C:/Users/Admin/.codex/skills/` and passed validation at the installed locations. The root `AGENTS.md` can route directly to their repository sources without requiring catalog refresh in the active session.
