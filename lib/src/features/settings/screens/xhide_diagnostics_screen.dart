import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

/// Local XHide diagnostics. The native recorder stores package/class names
/// and protection-state flags only; it never stores screen text or secrets.
class XHideDiagnosticsScreen extends StatefulWidget {
  const XHideDiagnosticsScreen({super.key});

  @override
  State<XHideDiagnosticsScreen> createState() => _XHideDiagnosticsScreenState();
}

class _XHideDiagnosticsScreenState extends State<XHideDiagnosticsScreen> {
  static const _channel = MethodChannel('openlock/enforcement');
  String _log = 'Memuat log...';
  bool _loading = false;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      final value = await _channel.invokeMethod<String>('getXHideDiagnosticLog');
      if (mounted) setState(() => _log = value ?? 'Log kosong.');
    } on PlatformException catch (error) {
      if (mounted) setState(() => _log = 'Gagal membaca log: ${error.message}');
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _copy() async {
    await Clipboard.setData(ClipboardData(text: _log));
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(content: Text('Log diagnostik disalin.')),
    );
  }

  Future<void> _clear() async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Hapus log diagnostik?'),
        content: const Text('Catatan yang tersimpan di perangkat akan dihapus.'),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: const Text('Batal'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, true),
            child: const Text('Hapus'),
          ),
        ],
      ),
    );
    if (confirmed != true) return;
    await _channel.invokeMethod<void>('clearXHideDiagnosticLog');
    await _load();
  }

  @override
  Widget build(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    return Scaffold(
      appBar: AppBar(
        title: const Text('Diagnostik XHide'),
        actions: [
          IconButton(
            tooltip: 'Muat ulang',
            onPressed: _loading ? null : _load,
            icon: const Icon(Icons.refresh),
          ),
        ],
      ),
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Card(
                child: Padding(
                  padding: const EdgeInsets.all(14),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(children: [
                        Icon(Icons.privacy_tip_outlined, color: colors.primary),
                        const SizedBox(width: 8),
                        const Expanded(
                          child: Text('Pencatatan lokal dan privat',
                              style: TextStyle(fontWeight: FontWeight.w700)),
                        ),
                      ]),
                      const SizedBox(height: 8),
                      const Text(
                        'Mencatat waktu, jenis peristiwa Accessibility, nama paket, '
                        'kelas jendela, serta status perlindungan. Teks layar, PIN, '
                        'pola, dan kata sandi tidak direkam.',
                      ),
                    ],
                  ),
                ),
              ),
              const SizedBox(height: 12),
              const Text('LOG PERISTIWA',
                  style: TextStyle(fontWeight: FontWeight.w700, letterSpacing: .8)),
              const SizedBox(height: 8),
              Expanded(
                child: Container(
                  width: double.infinity,
                  padding: const EdgeInsets.all(12),
                  decoration: BoxDecoration(
                    color: colors.surfaceContainerHighest,
                    borderRadius: BorderRadius.circular(12),
                  ),
                  child: _loading
                      ? const Center(child: CircularProgressIndicator())
                      : SingleChildScrollView(
                          child: SelectableText(
                            _log,
                            style: const TextStyle(
                              fontFamily: 'monospace',
                              fontSize: 11,
                              height: 1.45,
                            ),
                          ),
                        ),
                ),
              ),
              const SizedBox(height: 12),
              Row(children: [
                Expanded(
                  child: OutlinedButton.icon(
                    onPressed: _log.isEmpty ? null : _clear,
                    icon: const Icon(Icons.delete_outline),
                    label: const Text('Hapus log'),
                  ),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: FilledButton.icon(
                    onPressed: _loading ? null : _copy,
                    icon: const Icon(Icons.copy),
                    label: const Text('Salin log'),
                  ),
                ),
              ]),
            ],
          ),
        ),
      ),
    );
  }
}
