# Quartermaine Label Printer (QLP)

Android tablet app that prints labels on a SATO CL4NX (203 dpi) over Bluetooth, using SBPL.

**Current scope:** Coffee → 5 lb → Whole Bean (4×6 label). Tea, Misc, 1 lb, 12 oz and Ground are shown greyed out.

## Installing on the tablet
1. On the tablet, open **https://github.com/dzebertavage/label-printer/releases/latest** and download `QLP.apk`.
2. Open the download. Android will ask to allow installs from the browser/Files app the first time — allow it.
3. Updates: download the newest `QLP.apk` the same way and install over the top. Your coffee list is kept.

Every push to `main` builds a new APK automatically (GitHub Actions) and replaces the "latest" release.

## Using it
Coffee → 5 lb → Whole Bean → pick the coffee → pick the roast date → preview, set quantity → Print.
The red **STOP PRINT** button stops the transfer and sends the printer's cancel command.
The box in the top-right shows the printer link and its online/offline/error state; tap it to reconnect.

## Admin (PIN protected — "Admin" on the start screen)
- Add / edit / delete / reorder coffee names, with a live label preview. Names that don't fit
  (30 pt minimum, 3 lines maximum) can't be saved. Press Enter in a name to force a line break.
- **CSV import/export**: one name per row, first column, optional `name` header.
  Put `|` where you want a line break, e.g. `Arabian|Moka-Java`.
- **Label background**: replace with an Illustrator export — 203 ppi, whole 4×6 artboard
  (812 × 1218 px), BMP or PNG, with the name and date areas left blank. The app measures
  the logo, the "Sell by:" line and its colon automatically.
- Choose the printer (from paired Bluetooth devices), reconnect, see last transfer speed.

## Label rules
- Name: Liberation Sans Bold (Arimo-based, Arial-metric), 80 → 30 pt, wraps at spaces only, max 3 lines,
  leading 120%, centred horizontally within 0.12" margins and vertically (on cap height) between the logo
  and "Sell by:".
- Sell-by date: roast date + 90 days, MM/DD/YY, 34 pt, on the "Sell by:" baseline, centred between the
  colon and the right margin.
