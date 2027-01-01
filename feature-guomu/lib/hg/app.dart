import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'api/hg_api.dart';
import 'app_flags.dart';
import 'auth/app_controllers.dart';
import 'navigation/hg_route_observer.dart';
import 'pages/root_shell.dart';
import 'pages/settings_page.dart';
import '../tv/tv_root_page.dart';
import 'services/hg_announcement_service.dart';
import 'utils/hg_download_manager.dart';
import 'theme/hg_theme.dart';

/// 果幕自己的导航栈。内嵌在红果里时，宿主（开发者模式面板）要能把果幕的设置页
/// 直接压进来，所以这里保留一个全局 key，供平台通道回调使用。
final GlobalKey<NavigatorState> guomuNavigatorKey = GlobalKey<NavigatorState>(
  debugLabel: 'guomu-root-navigator',
);

const MethodChannel _tvSettingsChannel = MethodChannel('com.guomu.huangguo/tv');
bool _tvSettingsBound = false;

/// 宿主 → 果幕：`openSettings` 打开果幕自己的设置页（账号 / 播放与缓存 / 通知 / 权限）。
///
/// 果幕原本只在手机形态暴露设置与账号，TV 层没有入口；红果这边按统一收口的要求，
/// 把入口放在开发者模式面板里，这里只负责把现成页面推入导航栈，不重写任何设置 UI。
void _bindTvSettingsChannel() {
  if (_tvSettingsBound) return;
  _tvSettingsBound = true;
  _tvSettingsChannel.setMethodCallHandler((call) async {
    if (call.method == 'goHome') {
      // 宿主复用同一份果幕引擎，再次点「播放直达」时要把导航栈退回果幕首页，
      // 不能停在上次的设置页或播放页。
      final navigator = guomuNavigatorKey.currentState;
      if (navigator == null) return false;
      navigator.popUntil((route) => route.isFirst);
      return true;
    }
    if (call.method != 'openSettings') return null;
    final navigator = guomuNavigatorKey.currentState;
    if (navigator == null) return false;
    await navigator.push(
      MaterialPageRoute<void>(builder: (_) => const SettingsPage()),
    );
    return true;
  });
}

class GuomuApp extends StatelessWidget {
  const GuomuApp({
    super.key,
    required this.preferences,
    this.tvMode = false,
  });

  final SharedPreferences preferences;
  final bool tvMode;

  @override
  Widget build(BuildContext context) {
    kIsTv = tvMode;
    return MultiProvider(
      providers: [
        ChangeNotifierProvider<SourceController>(
          create: (_) {
            final controller = SourceController(preferences);
            unawaited(controller.startAutoDiscovery());
            return controller;
          },
        ),
        ProxyProvider<SourceController, HgApi>(
          update: (context, source, previous) {
            previous?.setSourceRouter(source);
            return previous ??
                (HgApi(
                  baseUrl: source.baseUrl,
                  preferences: preferences,
                  sourceRouter: source,
                )..warmStartup());
          },
        ),
        ChangeNotifierProvider<AuthController>(
          create: (context) =>
              AuthController(context.read<HgApi>(), preferences)
                ..restore(force: true),
        ),
        ChangeNotifierProvider<HgDownloadManager>(
          create: (context) =>
              HgDownloadManager(context.read<HgApi>(), preferences)..restore(),
        ),
        ChangeNotifierProvider<ThemeController>(
          create: (_) => ThemeController(preferences),
        ),
        ChangeNotifierProvider<HgAnnouncementController>(
          create: (_) => HgAnnouncementController(preferences)..bootstrap(),
        ),
      ],
      child: _GuomuMaterialApp(tvMode: tvMode),
    );
  }
}

class _HgScrollBehavior extends MaterialScrollBehavior {
  const _HgScrollBehavior();

  @override
  ScrollPhysics getScrollPhysics(BuildContext context) {
    switch (getPlatform(context)) {
      case TargetPlatform.iOS:
      case TargetPlatform.macOS:
        return const BouncingScrollPhysics(
          parent: AlwaysScrollableScrollPhysics(),
        );
      default:
        return const ClampingScrollPhysics(
          parent: AlwaysScrollableScrollPhysics(),
        );
    }
  }

  @override
  Widget buildOverscrollIndicator(
    BuildContext context,
    Widget child,
    ScrollableDetails details,
  ) {
    switch (getPlatform(context)) {
      case TargetPlatform.iOS:
      case TargetPlatform.macOS:
        return child;
      default:
        return super.buildOverscrollIndicator(context, child, details);
    }
  }
}

class _GuomuMaterialApp extends StatelessWidget {
  const _GuomuMaterialApp({required this.tvMode});

  final bool tvMode;

  @override
  Widget build(BuildContext context) {
    final themeMode = context.watch<ThemeController>().mode;
    context.watch<SourceController>();
    _bindTvSettingsChannel();
    return MaterialApp(
      title: '果幕 · Dramora',
      debugShowCheckedModeBanner: false,
      navigatorKey: guomuNavigatorKey,
      theme: buildHgTheme(Brightness.light),
      darkTheme: buildHgTheme(Brightness.dark),
      themeMode: tvMode ? ThemeMode.dark : themeMode,
      navigatorObservers: [hgRouteObserver],
      scrollBehavior: const _HgScrollBehavior(),
      locale: const Locale('zh', 'CN'),
      supportedLocales: const [Locale('zh', 'CN'), Locale('en')],
      localizationsDelegates: const [
        GlobalMaterialLocalizations.delegate,
        GlobalWidgetsLocalizations.delegate,
        GlobalCupertinoLocalizations.delegate,
      ],
      builder: (context, child) {
        final dark = Theme.of(context).brightness == Brightness.dark;
        return AnnotatedRegion<SystemUiOverlayStyle>(
          value: (dark ? SystemUiOverlayStyle.light : SystemUiOverlayStyle.dark)
              .copyWith(
                statusBarColor: Colors.transparent,
                systemNavigationBarColor: Colors.transparent,
              ),
          child: child ?? const SizedBox.shrink(),
        );
      },
      home: tvMode ? const TvRootPage() : const RootShell(),
    );
  }
}
