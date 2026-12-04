# AllFMS

An Android trainer for the Universal UNS-1 flight management system (SCN 1000/1100 series, the
UNS-1Ew / 1Fw / 1Lw family), as fitted to the Dash 8. The unit is drawn to look like the real
control display unit and its pages follow the Universal *FMS Reference Guide*. A built-in course of
58 lessons gives you tasks on the unit and checks each one against what the FMS actually did.
Press and hold any key, line or page for an explanation of it; CONTENTS has an overview of the
whole system.

**Not for navigation.** This is a learning aid, not a certified simulator.

## What is real and what is not

| Real | Invented for training |
| --- | --- |
| Keyboard layout, line select keys, page structure and entry logic | Airways (V9xx) and the five-letter fixes on them |
| Airports, runways, VORs and NDBs of Canada and the northern US ([OurAirports](https://ourairports.com/data/), public domain) | SIDs, STARs and approaches (RNAV only), built per runway with the ARINC names CFxx / FFxx / RWxx |
| Waypoint naming conventions, reference-number selection, NO LINK and GAP behaviour | The aircraft: a simple Dash 8-like model flown by an autopilot |

Pages for functions used in flight (NAV, DTO, holding, VNAV, FUEL, TUNE) are reconstructed from
general knowledge of the UNS-1, because the Reference Guide covers ground and planning functions
only. The exact wording and position of some fields will differ from the aircraft.

## Install

Every push to `main` builds the app. Open **Releases** on your phone, download `allfms.apk` and
open it. Builds are signed with a temporary key unless the `SIGNING_KEYSTORE_B64` secret is set
(the AllMetar keystore works); with a temporary key, uninstall the old version before installing
a new one.

## Layout of the code

- `app/src/main/java/.../core` is plain Java with no Android in it: `NavDb` (database), `Fms`
  (navigation computer and aircraft), `Cdu*` (pages and keys), `Lessons`, `Ui` (all drawing).
- `AppView` and `MainActivity` are the thin Android layer.
- `tools/build_navdata.py` rebuilds `assets/navdata.tsv` from the OurAirports CSV files.
- `tools/desktop/Render.java` draws the app to PNG on a desktop JVM for checking layouts.
- `LessonsTest` plays every lesson with a scripted solution, so a lesson that cannot be completed
  fails the build.

A hardware keyboard works: letters, digits, Enter, Backspace, F1-F5 for 1L-5L, F6-F10 for 1R-5R,
Page Up/Down for PREV/NEXT, F12 for ON/OFF.
