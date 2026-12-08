import 'dart:convert';

import 'package:flutter/services.dart';

import '../providers/settings_provider.dart';

/// Reads keys from Notepad's encrypted phone store through the Android host.
/// Secrets are intentionally not written into Kelivo's durable settings DB.
class NotepadKeyBridge {
  static const _channel = MethodChannel('com.zui.notes/kelivo');

  static Future<List<ProviderConfig>> loadProviderConfigs() async {
    final raw = await _channel.invokeMethod<String>('loadNotepadKeys');
    if (raw == null || raw.isEmpty) return const [];
    final decoded = jsonDecode(raw);
    if (decoded is! List) throw const FormatException('invalid_notepad_keys');
    final configs = <ProviderConfig>[];
    for (final item in decoded) {
      if (item is! Map) continue;
      final id = (item['id'] ?? '').toString();
      final provider = (item['provider'] ?? '').toString().toLowerCase();
      final name = (item['name'] ?? 'Notepad API key').toString();
      final secret = (item['secret'] ?? '').toString();
      if (id.isEmpty || secret.isEmpty) continue;

      final providerId = provider == 'nvidia'
          ? 'notepad-nvidia-$id'
          : provider == 'openrouter'
              ? 'notepad-openrouter-$id'
              : '';
      if (providerId.isEmpty) continue;

      final base = ProviderConfig.defaultsFor(
        provider == 'nvidia' ? 'NVIDIA NIM' : 'openrouter',
        displayName: provider == 'nvidia' ? 'NVIDIA NIM' : 'OpenRouter',
      );
      configs.add(base.copyWith(
        id: providerId,
        enabled: true,
        name: '$name · Notepad',
        apiKey: secret,
        baseUrl: provider == 'nvidia'
            ? 'https://integrate.api.nvidia.com/v1'
            : 'https://openrouter.ai/api/v1',
        models: provider == 'nvidia'
            ? const ['meta/llama-3.3-70b-instruct']
            : const ['openrouter/auto'],
        providerType: ProviderKind.openai,
        chatPath: '/chat/completions',
        useResponseApi: false,
      ));
    }
    return configs;
  }
}
