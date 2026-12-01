// SPDX-License-Identifier: GPL-3.0-or-later
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:path_provider/path_provider.dart';

import 'file_utils.dart';

/// Rutas de datos de la app. **Única fuente** de `<appSupport>/inklus` y de
/// sus subcarpetas: ningún servicio vuelve a construirlas a mano.
///
/// ```
/// inklus/
///   index.json · notebooks/ · notes/ · trash/        (StorageService)
///   images/ · restored/<id>/ · pdf_imports/          (imágenes)
///   templates/ · marketplace/ · versions/ · exports/
///   stats.json · reminders.json · calendar.json …
/// ```
abstract final class AppPaths {
  static const MethodChannel _hostChannel = MethodChannel('com.zui.notes/inklus');
  static Directory? _rootOverride;

  /// Android storage locations for the embedded editor come from its host
  /// Activity. This avoids a cold-engine race/missing registration on the
  /// path_provider Pigeon channel while retaining path_provider for standalone
  /// Flutter runs of this module.
  static Future<Directory> _androidPathOrPlugin(
    String hostMethod,
    Future<Directory> Function() pluginPath,
  ) async {
    if (Platform.isAndroid) {
      try {
        final path = await _hostChannel.invokeMethod<String>(hostMethod);
        if (path != null && path.isNotEmpty) return Directory(path);
      } on MissingPluginException {
        // The module can also run outside the Notepad host.
      } on PlatformException {
        // Fall back to the standard plugin if the host does not implement it.
      }
    }
    return pluginPath();
  }

  static Future<Directory> _supportDirectory() => _androidPathOrPlugin(
        'getApplicationSupportPath',
        getApplicationSupportDirectory,
      );

  /// Temporary cache directory (used for export and OCR intermediates).
  static Future<Directory> temporaryDirectory() => _androidPathOrPlugin(
        'getTemporaryPath',
        getTemporaryDirectory,
      );

  /// Carpeta raíz para tests (null = la real).
  @visibleForTesting
  static set rootOverride(Directory? dir) => _rootOverride = dir;

  /// `<appSupport>/inklus`, creada si no existe.
  static Future<Directory> root() async {
    final override = _rootOverride;
    if (override != null) return override;
    final support = await _supportDirectory();
    final dir = Directory('${support.path}/inklus');
    if (!await dir.exists()) await dir.create(recursive: true);
    return dir;
  }

  /// Subcarpeta [relative] de la raíz, creada si no existe.
  static Future<Directory> dir(String relative) async {
    final dir = Directory('${(await root()).path}/$relative');
    if (!await dir.exists()) await dir.create(recursive: true);
    return dir;
  }

  /// Archivo [name] en la raíz (no lo crea).
  static Future<File> file(String name) async => File('${(await root()).path}/$name');

  static Future<Directory> images() => dir('images');
  static Future<Directory> audio(String noteId) => dir('audio/${safeFileName(noteId) ?? '_'}');
  static Future<Directory> pdfImports() => dir('pdf_imports');
  static Future<Directory> templates() => dir('templates');
  static Future<Directory> exports() => dir('exports');

  /// Imágenes extraídas de un `.inklus` importado o restaurado.
  static Future<Directory> restored(String id) => dir('restored/$id');
}
