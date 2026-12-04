# Kelivo upstream and integration notes

- Upstream: https://github.com/Chevey339/kelivo
- Imported revision: `aedffe7426222ffce3a62211ca08443a39edb624`
- Upstream license: GNU Affero General Public License v3.0 (see `LICENSE` in this directory).
- Flutter/Dart requirement in that revision: Flutter `>=3.44.9`, Dart SDK `^3.12.1`. The repository's Actions workflow currently provisions Flutter 3.50.1.

The source is embedded as a Dart package dependency inside the existing Inklus Flutter module so Notepad can host both Flutter entrypoints using one engine/plugin build. `lib/main.dart` in the host module keeps the Inklus entrypoint; the Android `KelivoActivity` invokes the additional `kelivoMain` entrypoint. Imports were renamed from `package:Kelivo/` to `package:kelivo/` to conform to Dart package naming. Kelivo retains the compatible `xml ^7.0.1`, `petitparser ^7.2.0`, `share_plus ^12.0.2`, `file_picker ^10.3.10` and `package_info_plus ^8.3.1` constraints alongside its `archive ^4.5.2` dependency. Syncfusion Core, Sliders and PDF were updated together to `^35.1.37` so the PDF parser supports the host's xml 7 dependency. Inklus file-picker call sites use the 10.x API, avoiding conflicting Win32 plugin generations and major-version overrides. The Android build is still required to verify the integrated dependency graph and app APIs.

Notepad's Android host loads API-key metadata for the currently signed-in account and reads secrets only from `PhoneAiKeys` (AndroidX encrypted preferences backed by Android Keystore). Keys are handed to the Kelivo Flutter process in memory. Imported provider configs are tagged `notepad-` and their API-key field is blanked in every provider-config persistence path, so their secret is not copied into Kelivo's SQLite preferences. Reopening Kelivo refreshes the account's key set; removed server keys are reconciled from Notepad's encrypted store.

This is a substantial adaptation of an AGPL-3.0 program. Keep this directory's license and attribution with the source. Assess the license for the combined application before distributing a build; this note is not legal advice.
