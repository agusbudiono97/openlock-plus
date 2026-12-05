import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:path_provider/path_provider.dart';
import 'package:share_plus/share_plus.dart';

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
  bool _exporting = false;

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

  Future<void> _export() async {
    if (_exporting || _loading) return;
    setState(() => _exporting = true);
    try {
      final directory = await getTemporaryDirectory();
      final now = DateTime.now();
      final stamp = '${now.year}${now.month.toString().padLeft(2, '0')}'
          '${now.day.toString().padLeft(2, '0')}_'
          '${now.hour.toString().padLeft(2, '0')}'
          '${now.minute.toString().padLeft(2, '0')}'
          '${now.second.toString().padLeft(2, '0')}';
      final file = File('${directory.path}/OpenLock-diagnostik-$stamp.txt');
      await file.writeAsString(_report, flush: true);
      if (!mounted) return;
      await Share.shareXFiles(
        [XFile(file.path, mimeType: 'text/plain')],
        text: 'Laporan diagnostik launcher OpenLock',
      );
    } catch (error) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Gagal mengekspor laporan: $error')),
      );
    } finally {
      if (mounted) setState(() => _exporting = false);
    }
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
                '4. Buka halaman ini lagi, lalu ekspor file laporan.',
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
                onPressed: _loading || _exporting ? null : _export,
                icon: _exporting
                    ? const SizedBox(
                        width: 18,
                        height: 18,
                        child: CircularProgressIndicator(strokeWidth: 2),
                      )
                    : const Icon(Icons.file_download_outlined),
                label: Text(
                  _exporting ? 'Menyiapkan file...' : 'Ekspor laporan (.txt)',
                ),
              ),
              const SizedBox(height: 4),
              TextButton.icon(
                onPressed: _loading ? null : _copy,
                icon: const Icon(Icons.copy),
                label: const Text('Salin teks (alternatif)'),
              ),
              const SizedBox(height: 8),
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
