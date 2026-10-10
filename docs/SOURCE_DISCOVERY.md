# Add bank and wallet sources — 1.0.3

## User flow

1. Tap **Nguồn tiền / Money sources** in the top bar from any main screen.
2. Tap **Thêm ngân hàng / ví / Add bank / wallet** at the top of the source screen.
3. Select bank/wallet app suggestions, or enter a name in search. Search ignores
   Vietnamese accents and capitalization; it searches all visible installed apps.
   **Tất cả app / All apps** also exposes apps not recognized by discovery hints.
4. Select several apps individually, or explicitly select the unconfigured
   suggestions. Tap **Thêm N nguồn / Add N sources** to enable those selections.
5. Grant Android notification access when requested by the setup screen. Sources
   already configured are marked **Đã thêm / Already added** in the picker.

The top-bar entry and top-of-screen add button remain available after the first
source is added. The first unconfigured launch presents a setup question on the
dashboard, with **Tìm app trên máy / Find apps on device** and **Để sau / Later**.
Deferral is saved; the permanent top-bar entry remains available afterward.

## Behavior

- Discovery queries launchable apps in the current Android profile. Existing
  launcher-intent package visibility is reused; no QUERY_ALL_PACKAGES or network
  permission is added. The refresh action scans the current list again.
- Financial names/brands provide suggestions, not proof of package ownership.
  No scan enables capture automatically. Only confirmed selections are saved.
- TPBank/VIB mappings use existing suggestion matching, and MoMo's dedicated
  parser still requires its exact package. If a dedicated source is already
  mapped to another app, adding a second app preserves that mapping and creates
  an additional generic source instead of replacing it.
- Re-adding an existing generic source re-enables it without deleting learned
  rules or changing its saved name/type. Bulk saves are atomic; invalid entries
  do not leave partially enabled selections. Up to 50 generic sources remain
  supported by the existing codec.
- Unrecognized app notifications remain subject to existing conservative
  parsing and review. Finding an app does not establish parser readiness.
- Technical parser/sample configuration is under **Tùy chọn nâng cao và mẫu
  thông báo / Advanced options and notification samples**. Manual/template source
  configuration remains available alongside quick app selection.

No complete-bank-catalog claim is made: unfamiliar names, headless apps or apps
in another profile can be absent from suggestions or the launchable-app list.

## Verification (2026-10-08)

- Full local run: 201 tests, zero failures/errors; debug, release and Android test
  APK builds succeeded. Lint: zero errors, two existing warnings (installer label
  and SharedPreferences KTX suggestion).
  Log: `app/build/reports/verification/20261008-184112-676611-local.log`.
- Android 16 KB emulator (`emulator-5556`, PAGE_SIZE=16384): debug APK and test APK
  installed successfully; 11 focused native tests passed, covering source search,
  second source addition, legacy template learning, navigation, capture health,
  backup destination handling and encrypted notification replay.
  Log: `app/build/reports/verification/20261008-185157-227006-device-targeted.log`.
- The full native run executed 112 tests with seven failures. Two related test
  selectors were corrected (localized expense label and scrolling to lazily
  composed capture help); the focused rerun above passed. Five other legacy
  tests still hardcode Vietnamese labels on an English emulator: LearnedFeatures
  (one), ManualReview (three), Planning (one). The full native suite is **not**
  reported as passing; process recovery steps were not reached in that run.
  Report: `app/build/reports/device-acceptance/extended-sources-full-regression-final.txt`.
- Release 1.0.3 APK signature verified with apksigner; all 12 packaged native
  libraries passed ELF/ZIP 16 KB alignment inspection. The release APK itself
  was not installed in this emulator run, which retains the debug installation.
- Narrow-screen local picker image:
  `app/build/reports/ui-screenshots/source-app-picker.png` (dialog content crop).

## Compact layout (1.0.4)

- The top-bar wallet icon opens money sources; its accessible label remains
  Money sources / Ngu?n ti?n. The four bottom destinations retain visible labels.
- Added sources use compact rows with an enable switch and edit/delete icons.
  Built-in sources retain their dedicated parser controls under Advanced.
- Manual template creation appears only after expanding Advanced. Quick app
  selection remains the primary add action.
- Device permission instructions expand on demand. The picker refresh action is
  an icon; redundant unselected-row instructions and the duplicate language
  heading were removed.
- This layout revision uses build/lint checks; the 1.0.3 test results above are
  historical and do not establish test coverage for 1.0.4.

1.0.4 evidence: debug/release build succeeded; lint zero errors and two existing
warnings. Log: `app/build/reports/verification/20261008-185941-317650-local.log`.
No tests were run for this layout revision. Debug installation and activity launch
succeeded on emulator-5556. English source screen was visually inspected:
`app/build/reports/ui-screenshots/source-manager-compact.png` (empty source list).
Populated lists and large-font layouts were not visually verified in this run.

## 1.0.5 UX revision

The current layout supersedes the compact 1.0.4 rows described above. Money
sources has a visible labeled entry and a primary Add source action. App
selection uses a full-height searchable screen with a fixed confirmation
button. Source names, switches and labeled edit/delete actions occupy separate
rows. Manual source setup remains under Advanced. Delete asks for confirmation;
saved transactions remain available.

Small-screen navigation adapts to a two-row layout. Source forms keep Save above
the keyboard. English and Vietnamese layouts, populated source rows and long
names were inspected at 320 dp / 150% text on the existing emulator. Temporary
source settings and display/locale overrides were restored afterwards.

See [UX_REVIEW.md](UX_REVIEW.md) for full-app changes, final 1.0.5 build evidence
and inspection limits. Earlier test counts in this document are historical;
no automated regression suite was run for 1.0.5.
