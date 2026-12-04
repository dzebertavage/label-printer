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

## Language
The **English / Español** switch at the top of every screen changes the app's prompts, buttons and messages.
Coffee names and everything printed on the labels stay in English.

## Admin (PIN protected — "Admin" on the start screen)
- Add / edit / delete / reorder coffee names, with a live label preview. Names that don't fit
  (30 pt minimum, 3 lines maximum) can't be saved. Press Enter in a name to force a line break.
- Font size per coffee: automatic (largest that fits) or set manually (30–80 pt in 0.5 pt steps).
- **CSV import/export**: columns `name,size` (header optional). Put `|` where you want a line break,
  e.g. `Arabian|Moka-Java`. Leave `size` blank for automatic sizing.
- **Label background**: replace with an Illustrator export — 203 ppi, whole 4×6 artboard
  (812 × 1218 px), BMP or PNG, with the name and date areas left blank. The app measures
  the logo, the "Sell by:" line and its colon automatically.
- Choose the printer (from paired Bluetooth devices), reconnect, see last transfer speed.

## Label rules
- Name: Arimo Bold (Arial-metric), 80 → 30 pt (or a fixed size set in Admin), wraps at spaces only,
  max 3 lines, leading 120%, centred horizontally within 0.12" side margins and vertically (on cap height)
  in the area from 0.2" below the logo to 0.2" above "Sell by:".
- Sell-by date: Arimo Bold, roast date + 90 days, MM/DD/YY, 34 pt, on the "Sell by:" baseline, centred between the
  colon and the right margin.
