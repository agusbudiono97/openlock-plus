import 'dart:async';
import 'package:core_theme/core_theme.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:openlock/src/core/di.dart';
import 'package:openlock/src/core/theme/theme_palette.dart';
import 'package:openlock/src/core/router/app_router.dart';

class OpenLockApp extends ConsumerStatefulWidget {
  const OpenLockApp({super.key});

  @override
  ConsumerState<OpenLockApp> createState() => _OpenLockAppState();
}

class _OpenLockAppState extends ConsumerState<OpenLockApp> {
  late final ThemePaletteController _palette;

  @override
  void initState() {
    super.initState();
    _palette = ThemePaletteController();
    unawaited(_palette.load());
  }

  @override
  void dispose() {
    _palette.dispose();
    super.dispose();
  }

  ThemeData _motionTheme(Brightness brightness) {
    final base = AppTheme.seeded(brightness, _palette.seed);
    final scheme = base.colorScheme.copyWith(
      secondary: const Color(0xFFFFA51F),
      tertiary: const Color(0xFFED6F83),
      primary: const Color(0xFFFFA51F),
      surface: brightness == Brightness.light
          ? const Color(0xFFFFFFFF)
          : const Color(0xFF211D2D),
      onSurface: brightness == Brightness.light
          ? const Color(0xFF171923)
          : const Color(0xFFF4F0FA),
      onSurfaceVariant: brightness == Brightness.light
          ? const Color(0xFF596171)
          : const Color(0xFFB7AEC6),
      outlineVariant: brightness == Brightness.light
          ? const Color(0xFFE7E8E9)
          : const Color(0xFF3A3448),
    );
    return base.copyWith(
      colorScheme: scheme,
      scaffoldBackgroundColor: brightness == Brightness.dark
          ? const Color(0xFF15121F)
          : const Color(0xFFF8F8F4),
      // Material's forward transition gives pushed pages a short, coherent
      // entrance without changing navigation or page state.
      pageTransitionsTheme: const PageTransitionsTheme(
        builders: {
          TargetPlatform.android: FadeForwardsPageTransitionsBuilder(),
        },
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final router = ref.watch(appRouterProvider);
    final appearance = ref.watch(appearanceProvider);
    return ThemePaletteScope(
      controller: _palette,
      child: ListenableBuilder(
      listenable: Listenable.merge([appearance, _palette]),
      builder: (context, _) => MaterialApp.router(
        title: 'OpenLock',
        theme: _motionTheme(Brightness.light),
        darkTheme: _motionTheme(Brightness.dark),
        themeMode: appearance.mode,
        scrollBehavior: const MaterialScrollBehavior().copyWith(
          physics: const BouncingScrollPhysics(
            parent: AlwaysScrollableScrollPhysics(),
          ),
        ),
        routerConfig: router,
        debugShowCheckedModeBanner: false,
      ),
      ),
    );
  }
}
