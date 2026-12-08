// SPDX-License-Identifier: GPL-3.0-or-later
import 'dart:convert';

import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../models/note.dart';
import '../models/notebook.dart';
import '../models/stroke.dart';
import '../services/storage_service.dart';
import 'home_screen.dart';

const _hostChannel = MethodChannel('com.zui.notes/inklus');

/// Opens the full Inklus editor for one Notepad note, reusing Inklus' local
/// notebook storage so every canvas feature (tools, pages, undo, export, etc.)
/// is available without exposing a second library picker first.
class EmbeddedNoteScreen extends StatefulWidget {
  const EmbeddedNoteScreen({super.key, required this.noteId, this.legacySketch});

  final String noteId;
  final String? legacySketch;

  @override
  State<EmbeddedNoteScreen> createState() => _EmbeddedNoteScreenState();
}

class _EmbeddedNoteScreenState extends State<EmbeddedNoteScreen> {
  late final Future<Note> _note = _openNote();
  String get _notebookId => 'notepad-${widget.noteId}';

  Future<Note> _openNote() async {
    final storage = StorageService.instance;
    var notebook = await storage.loadNotebook(_notebookId);
    if (notebook == null) {
      final note = Note.newBlank(id: widget.noteId, title: 'Notepad drawing');
      _importLegacySketch(note, widget.legacySketch);
      notebook = Notebook(id: _notebookId, title: 'Notepad drawings', notes: [note]);
      await storage.saveNotebook(notebook);
      return note;
    }

    final existing = notebook.notes.where((note) => note.id == widget.noteId).firstOrNull;
    if (existing != null) return existing;

    final note = Note.newBlank(id: widget.noteId, title: 'Notepad drawing');
    _importLegacySketch(note, widget.legacySketch);
    notebook.notes.add(note);
    await storage.saveNotebook(notebook);
    return note;
  }

  void _importLegacySketch(Note note, String? encoded) {
    if (encoded == null || encoded.isEmpty || note.pages.isEmpty) return;
    try {
      final decoded = utf8.decode(base64Url.decode(base64Url.normalize(encoded)));
      var strokeIndex = 0;
      for (final rawStroke in decoded.split('|')) {
        final points = <StrokePoint>[];
        for (final pair in rawStroke.split(';')) {
          final values = pair.split(',');
          if (values.length != 2) continue;
          final x = double.tryParse(values[0]);
          final y = double.tryParse(values[1]);
          if (x == null || y == null) continue;
          // Legacy Notepad sketches use normalized 0..1 page coordinates.
          points.add(StrokePoint((x - .5) * 1000, (y - .5) * 1400, .5));
        }
        if (points.isNotEmpty) {
          note.pages.first.strokes.add(Stroke(
            id: 'notepad-legacy-${note.id}-${strokeIndex++}',
            points: points,
            tool: ToolType.pen,
            colorValue: 0xFF286A54,
            size: 3,
          ));
        }
      }
      if (strokeIndex > 0) note.updatedAt = DateTime.now();
    } catch (_) {
      // Keep the editor usable if an old sketch payload is malformed.
    }
  }

  Future<void> _closeToNotepad() async {
    try {
      await _hostChannel.invokeMethod<void>('close');
    } on PlatformException {
      // Host is already closing; the Flutter route can safely remain mounted.
    }
  }

  @override
  Widget build(BuildContext context) => FutureBuilder<Note>(
        future: _note,
        builder: (context, snapshot) {
          if (snapshot.hasError) {
            return Scaffold(
              appBar: AppBar(leading: BackButton(onPressed: _closeToNotepad), title: const Text('Inklus drawing')),
              body: Center(child: Text('Could not open this drawing: ${snapshot.error}')),
            );
          }
          final note = snapshot.data;
          if (note == null) return const Scaffold(body: Center(child: CircularProgressIndicator()));
          return HomeScreen(note: note, notebookId: _notebookId, onExit: _closeToNotepad);
        },
      );
}
