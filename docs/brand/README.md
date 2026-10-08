# AutoLedger identity

The Material-inspired wallet represents personal money management, with a mint card suggesting organized financial records. Filled rounded shapes, a simple clasp and an indigo (#4055B5), soft white (#F5F3FF) and mint (#8CE8C6) palette keep the symbol readable at small sizes. No lettering is embedded in the launcher icon. This replaces the earlier outline ledger design.

- `autoledger-icon.svg`: scalable icon with rounded slate background.
- `autoledger-mark.svg`: vector symbol with transparent background, for dark surfaces.
- `autoledger-icon-1024.png`: 1024 px icon export.
- `autoledger-mark-1024.png`: transparent 1024 px symbol, for dark surfaces.
- `preview.png`: 512 px preview.

Android uses adaptive foreground/background vectors and a white monochrome variant for themed icons. Raster fallbacks are provided at all five launcher densities. The mark fits within the adaptive icon safe area; Android selects the outer mask.

Regenerate assets with `python scripts/Generate-BrandAssets.py` (Pillow required). These are original geometric vector assets, without external fonts or stock imagery.
