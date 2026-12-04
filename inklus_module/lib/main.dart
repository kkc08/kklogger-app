// SPDX-License-Identifier: GPL-3.0-or-later
import 'dart:async';
import 'dart:ui';

import 'package:material_ui/material_ui.dart';
import 'package:kelivo/main.dart' as kelivo_app;

import 'app.dart';
import 'ui/notebook_library.dart' show launchFiles;
import 'services/error_log.dart';

@pragma('vm:entry-point')
Future<void> kelivoMain(List<String> args) => kelivo_app.main(args);

void main(List<String> args) {
  launchFiles = args.where((a) => a.toLowerCase().endsWith('.inklus')).toList();
  // Todo (binding + runApp) dentro de la misma zona para evitar el aviso
  // "Zone mismatch" de Flutter.
  runZonedGuarded(
    () {
      WidgetsFlutterBinding.ensureInitialized();

      // Errores de framework: reporte por defecto (pantalla roja en debug,
      // log en release) + registro local (ver ErrorLog; nunca sale del
      // dispositivo salvo que el usuario lo comparta).
      FlutterError.onError = (details) {
        FlutterError.presentError(details);
        ErrorLog.record(details.exception, details.stack,
            context: details.context?.toDescription());
      };
      // Errores asíncronos del motor/plugins.
      PlatformDispatcher.instance.onError = (error, stack) {
        ErrorLog.record(error, stack, context: 'plataforma');
        return true;
      };

      final initialRoute = WidgetsBinding.instance.platformDispatcher.defaultRouteName;
      final uri = Uri.tryParse(initialRoute);
      final embeddedNoteId = uri?.path == '/embedded' ? uri?.queryParameters['noteId'] : null;
      final legacySketch = uri?.path == '/embedded' ? uri?.queryParameters['legacySketch'] : null;
      runApp(InklusApp(embeddedNoteId: embeddedNoteId, legacySketch: legacySketch));
    },
    (error, stackTrace) {
      debugPrint('Uncaught exception: $error');
      debugPrintStack(stackTrace: stackTrace);
      ErrorLog.record(error, stackTrace);
    },
  );
}
