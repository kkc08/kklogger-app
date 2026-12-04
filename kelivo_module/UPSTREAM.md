# Kelivo upstream and integration notes

- Upstream: https://github.com/Chevey339/kelivo
- Imported revision: `aedffe7426222ffce3a62211ca08443a39edb624`
- Upstream license: GNU Affero General Public License v3.0 (see `LICENSE` in this directory).
- Flutter/Dart requirement in that revision: Flutter `>=3.44.9`, Dart SDK `^3.12.1`. The repository's Actions workflow currently provisions Flutter 3.50.1.

The source is embedded as a Dart package dependency inside the existing Inklus Flutter module so Notepad can host both Flutter entrypoints using one engine/plugin build. `lib/main.dart` in the host module keeps the Inklus entrypoint; the Android `KelivoActivity` invokes the additional `kelivoMain` entrypoint. Imports were renamed from `package:Kelivo/` to `package:kelivo/` to conform to Dart package naming. The `xml`, `petitparser`, `share_plus`, `file_picker` and `package_info_plus` constraints were aligned with the host dependency graph (`^7.0.1`, `^7.2.0`, `^13.3.0`, `^13.4.1` and `^10.2.2` respectively); verify compatibility through the Android build. The host module overrides `xml` to `^7.0.1` to reconcile Kelivo's Syncfusion PDF constraint with the host, and `device_info_plus` to `^13.3.0` so the clipboard package resolves against the Win32 6 API needed by current host plugins. Kelivo's legacy BitsDojo desktop-window dependency was removed and its window bounds now use `window_manager`, avoiding its incompatible Win32 FFI API. Both package overrides require compatibility verification through the Android build.

Notepad's Android host loads API-key metadata for the currently signed-in account and reads secrets only from `PhoneAiKeys` (AndroidX encrypted preferences backed by Android Keystore). Keys are handed to the Kelivo Flutter process in memory. Imported provider configs are tagged `notepad-` and their API-key field is blanked in every provider-config persistence path, so their secret is not copied into Kelivo's SQLite preferences. Reopening Kelivo refreshes the account's key set; removed server keys are reconciled from Notepad's encrypted store.

This is a substantial adaptation of an AGPL-3.0 program. Keep this directory's license and attribution with the source. Assess the license for the combined application before distributing a build; this note is not legal advice.
