import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

/// Temporary screen for exporting narrowly-scoped XOS launcher event logs.
class SelfProtectionDiagnosticsScreen extends StatefulWidget {
  const SelfProtectionDiagnosticsScreen({super.key});

  @override
  State<SelfProtectionDiagnosticsScreen> createState() =>
      _SelfProtectionDiagnosticsScreenState();
}

class _SelfProtectionDiagnosticsScreenState
    extends State<SelfProtectionDiagnosticsScreen> {
  static const _channel = MethodChannel('openlock/enforcement');
  String _report = 'Memuat log...';
  bool _loading = false;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      final value = await _channel.invokeMethod<String>(
        'getSelfProtectionDiagnostics',
      );
      if (!mounted) return;
      setState(() {
        _report = value ?? '{"events":[]}';
        _loading = false;
      });
    } on PlatformException catch (error) {
      if (!mounted) return;
      setState(() {
        _report = 'Gagal membaca log: ${error.message}';
        _loading = false;
      });
    }
  }

  Future<void> _clear() async {
    await _channel.invokeMethod<void>('clearSelfProtectionDiagnostics');
    await _load();
  }

  Future<void> _copy() async {
    await Clipboard.setData(ClipboardData(text: _report));
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(content: Text('Log diagnostik disalin')),
    );
  }

  @override
  Widget build(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    return Scaffold(
      appBar: AppBar(title: const Text('Diagnostik launcher')),
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              const Text(
                'Pencatatan hanya menyimpan metadata event dan teks yang '
                'berkaitan dengan OpenLock, XHide, Sembunyikan, atau Info aplikasi. '
                'Tidak merekam isi layar aplikasi lain.',
              ),
              const SizedBox(height: 12),
              Text(
                '1. Tekan Bersihkan log.\n'
                '2. Uji Info aplikasi dari ikon OpenLock.\n'
                '3. Kembali, lalu uji Sembunyikan Aplikasi Ini. '
                'Jangan tekan konfirmasi di XHide.\n'
                '4. Buka halaman ini lagi dan salin log.',
                style: TextStyle(color: colors.onSurfaceVariant),
              ),
              const SizedBox(height: 12),
              Row(
                children: [
                  Expanded(
                    child: OutlinedButton.icon(
                      onPressed: _loading ? null : _clear,
                      icon: const Icon(Icons.delete_outline),
                      label: const Text('Bersihkan log'),
                    ),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: FilledButton.icon(
                      onPressed: _loading ? null : _load,
                      icon: const Icon(Icons.refresh),
                      label: const Text('Muat ulang'),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 8),
              FilledButton.icon(
                onPressed: _loading ? null : _copy,
                icon: const Icon(Icons.copy),
                label: const Text('Salin log diagnostik'),
              ),
              const SizedBox(height: 12),
              Expanded(
                child: Container(
                  padding: const EdgeInsets.all(12),
                  decoration: BoxDecoration(
                    color: colors.surfaceContainerHighest,
                    borderRadius: BorderRadius.circular(12),
                  ),
                  child: _loading
                      ? const Center(child: CircularProgressIndicator())
                      : SingleChildScrollView(
                          child: SelectableText(
                            _report,
                            style: const TextStyle(
                              fontFamily: 'monospace',
                              fontSize: 11,
                            ),
                          ),
                        ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
