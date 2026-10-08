# Vietnamese and English — 2026-10-03

Settings → Language offers **Tiếng Việt**, **English**, and **System default**. The app uses Android 13+ LocaleManager applicationLocales, consistent with minSdk 33. `android:localeConfig` advertises both languages in Android Settings. Android persists the preference and recreates the Activity on a locale change. See [Android per-app languages](https://developer.android.com/guide/topics/resources/app-languages).

`values/strings.xml` is the Vietnamese fallback; `values-vi` explicitly supports Vietnamese and `values-en` supports English. There are 311 matching string keys across the main and review resources, plus localized notification-count plurals. App bundles include both languages (`enableSplit=false`), so switching works offline.

UI menus, forms, alerts, accessibility labels, empty states, charts, task messages and controlled review diagnostics use resource strings. AppText resolves application resources outside composition and keeps only a weak Application reference. Persisted task messages are rendered in the current locale through a bounded resource-backed diagnostic catalog. Raw notification content is not translated.

Default categories are translated at display time using stable IDs and isDefault. Custom names, descriptions, rules, financial values, source settings and report time zone stay unchanged; no database migration is required. Money displays as `50.000 đ` in Vietnamese and `50,000 VND` in English. Dates use localized display patterns; date/time entry retains explicit yyyy-MM-dd and HH:mm formats. Internal parser/status codes in the diagnostic sample view and CSV field names remain stable technical identifiers.

Validation:

- **89 local tests pass**. Localization tests cover both resource configurations, custom-name preservation, monetary formatting, singular/plural counts, diagnostic translation, and matching translation keys/format arguments.
- **39 device instrumentation tests pass** on Pixel 7 API 33, including switching Vietnamese → English → Vietnamese → system default, Activity recreation, default-category labels, English history/review/dashboard, and unchanged stored categories/source/time-zone settings.
- English preference was independently checked after `am force-stop` and reopening: framework locales remained `[en]` and the screen showed English labels. Restored Vietnamese after QA.
- Offline debug/test/release builds pass; lint reports **0 errors, 14 existing dependency warnings**. No new permissions or online translation service were added. Release APK remains unsigned.

Native screenshots: `app/build/reports/device-acceptance/settings-en.png`, `settings-vi.png`, `categories-en.png`, `dashboard-en.png`. Runner log: `language-instrumentation.txt` in the same directory. These checks do not replace bank/OEM notification-delivery acceptance.
