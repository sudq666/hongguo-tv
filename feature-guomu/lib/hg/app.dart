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
import 'pages/settings_page.dart';
import '../tv/tv_root_page.dart';
import 'services/hg_announcement_service.dart';
import 'utils/hg_download_manager.dart';
import 'theme/hg_theme.dart';
import '../main.dart' show guomuHostThemeTick, applyGuomuHostTheme;

/// 果幕自己的导航栈。内嵌在红果里时，宿主（开发者模式面板）要能把果幕的设置页
/// 直接压进来，所以这里保留一个全局 key，供平台通道回调使用。
final GlobalKey<NavigatorState> guomuNavigatorKey = GlobalKey<NavigatorState>(
  debugLabel: 'guomu-root-navigator',
);

const MethodChannel _tvSettingsChannel = MethodChannel('com.guomu.huangguo/tv');
bool _tvSettingsBound = false;

/// 宿主「果幕 · 设置与账号」直达时压进来的那条设置页路由。
///
/// 宿主在内嵌页首帧起来前会按 0ms / 1500ms / 4000ms 连发几次 openSettings
/// （见 GuomuFlutterActivity.requestSettingsPage），Dart 侧如果不判重，
/// 每收到一次就 push 一层设置页，用户就会出现"按一次返回还在设置里、
/// 要连按两次三次才退出去"。这里用这条记录做幂等：栈里已有宿主直达的
/// 设置页时直接回 true，不再压第二层。
Route<void>? _hostSettingsRoute;

/// 设置页以「宿主直达」身份退出前调用：把上面的路由记录清掉，
/// 否则内嵌页关掉后记录残留，宿主下次再点「果幕 · 设置与账号」会被判重吃掉。
void releaseHostSettingsRoute() {
  _hostSettingsRoute = null;
}

/// 宿主 → 果幕：`openSettings` 打开果幕自己的设置页（账号 / 播放与缓存 / 通知 / 权限）。
///
/// 果幕原本只在手机形态暴露设置与账号，TV 层没有入口；红果这边按统一收口的要求，
/// 把入口放在开发者模式面板里，这里只负责把现成页面推入导航栈，不重写任何设置 UI。
void _bindTvSettingsChannel() {
  if (_tvSettingsBound) return;
  _tvSettingsBound = true;
  _tvSettingsChannel.setMethodCallHandler((call) async {
    if (call.method == 'hostTheme') {
      // 宿主「外观」变了会主动推过来（引擎预热复用，Dart 侧不会重启，
      // 只靠进页面时拉一次会在通道未挂好时失败）。
      applyGuomuHostTheme(call.arguments);
      return true;
    }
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
    // 宿主会重发 openSettings，栈里已经有宿主直达的设置页就不再叠一层。
    if (_hostSettingsRoute != null) return true;
    final route = MaterialPageRoute<void>(
      settings: const RouteSettings(name: 'guomu-host-settings'),
      // fromHost：这条设置页底下垫着的是果幕电视首页，一次返回必须直接回
      // 红果宿主的开发者模式面板，而不是先退回果幕首页再退一次。
      builder: (_) => const SettingsPage(fromHost: true),
    );
    _hostSettingsRoute = route;
    unawaited(
      navigator.push(route).whenComplete(() {
        if (_hostSettingsRoute == route) _hostSettingsRoute = null;
      }),
    );
    return true;
  });
}

class GuomuApp extends StatelessWidget {
  const GuomuApp({super.key, required this.preferences, this.tvMode = false});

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
    // 宿主改了主题色/深浅后在这里整体重建，果幕所有页面立刻换色。
    return ValueListenableBuilder<int>(
      valueListenable: guomuHostThemeTick,
      builder: (context, _, _) => MaterialApp(
        title: '果幕 · Dramora',
        debugShowCheckedModeBanner: false,
        navigatorKey: guomuNavigatorKey,
        theme: buildHgTheme(Brightness.light),
        darkTheme: buildHgTheme(Brightness.dark),
        // 电视形态不再强制深色：宿主「外观」切到浅色后，果幕必须跟着变浅，
        // 否则三套界面拼在一起深浅都不一致。HgPalette 由宿主通道同步。
        themeMode: tvMode
            ? (HgPalette.isDark ? ThemeMode.dark : ThemeMode.light)
            : themeMode,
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
            value:
                (dark ? SystemUiOverlayStyle.light : SystemUiOverlayStyle.dark)
                    .copyWith(
                      statusBarColor: Colors.transparent,
                      systemNavigationBarColor: Colors.transparent,
                    ),
            child: child ?? const SizedBox.shrink(),
          );
        },
        home: const TvRootPage(),
      ),
    );
  }
}
