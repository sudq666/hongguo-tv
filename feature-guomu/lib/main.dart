import 'dart:async';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:path_provider/path_provider.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'hg/app.dart';
import 'hg/services/hg_background_worker.dart';
import 'hg/services/hg_notification_service.dart';
import 'hg/theme/hg_theme.dart';

/// Host capability probe.
///
/// A TV box reports either the television UI mode or the leanback feature, and
/// the host answers on this channel. Everything else keeps the original touch
/// layout, so the same package still runs on a phone.
const MethodChannel _hostChannel = MethodChannel('com.guomu.huangguo/tv');

/// 宿主外观变化时递增，用来让 MaterialApp 重建主题。
final ValueNotifier<int> guomuHostThemeTick = ValueNotifier<int>(0);

/// Test-only override, reachable through `--dart-define=GUOMU_FORCE_TV=true`.
const bool _forceTv = bool.fromEnvironment('GUOMU_FORCE_TV');

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  _installErrorHandlers();
  // 宿主会在通道上主动推 hostTheme（见 hg/app.dart 的 _bindTvSettingsChannel：
  // com.guomu.huangguo/tv 只有一个 handler，宿主推送统一在那里处理）。
  // Nothing may be awaited before the first frame: a slow or missing platform
  // reply must never leave the user staring at a blank screen.
  runApp(const _GuomuBootstrapApp());
}

/// 应用宿主推来的外观快照：强调色/副色/深浅，并让 MaterialApp 重建主题。
void applyGuomuHostTheme(Object? raw) {
  if (raw is! Map) return;
  final accent = raw['accent'];
  final accent2 = raw['accent2'];
  final dark = raw['dark'];
  HgPalette.apply(
    accent: accent is int ? Color(accent & 0xFFFFFFFF) : null,
    accent2: accent2 is int ? Color(accent2 & 0xFFFFFFFF) : null,
    dark: dark is bool ? dark : null,
  );
  guomuHostThemeTick.value++;
}

Future<bool> _detectTvMode() async {
  if (kIsWeb) return false;
  if (_forceTv) return true;
  try {
    return await _hostChannel
        .invokeMethod<bool>('isTv')
        .timeout(const Duration(seconds: 3)) ??
        true;
  } catch (error) {
    debugPrint('Guomu TV detection skipped: $error');
    // 果幕现在是红果TV单一安装包里的内嵌模块，宿主必然是电视端。
    // 宿主主线程忙（首次挂载 FlutterView 可能卡若干秒）会让 isTv 回包晚于超时，
    // 这种情况下必须按电视形态兜底，绝不能回落手机壳（RootShell）。
    return true;
  }
}

/// 读取宿主「外观」里当前生效的强调色/副色与深浅，写进 [HgPalette]。
///
/// 果幕原本把主题色写死成宿主默认青，宿主换成别的主题或自定义强调色后，
/// 果幕的焦点环、选中态就跟红果对不上。通道缺失（独立运行/旧宿主）时保持默认值。
Future<void> _syncHostTheme() async {
  if (kIsWeb) return;
  try {
    final theme = await _hostChannel
        .invokeMapMethod<String, Object?>('getHostTheme')
        .timeout(const Duration(seconds: 3));
    if (theme != null) applyGuomuHostTheme(theme);
  } catch (error) {
    debugPrint('Guomu host theme sync skipped: $error');
  }
}

void _installErrorHandlers() {
  FlutterError.onError = (details) {
    FlutterError.presentError(details);
    _recordCrash('flutter', '${details.exceptionAsString()}\n${details.stack}');
  };
  PlatformDispatcher.instance.onError = (error, stack) {
    _recordCrash('platform', '$error\n$stack');
    return true;
  };
  // A broken widget must stay readable on a TV instead of turning grey.
  ErrorWidget.builder = (details) => _GuomuErrorCard(
    message: details.exceptionAsString(),
  );
}

void _recordCrash(String kind, String text) {
  debugPrint('Guomu crash [$kind]: $text');
  unawaited(() async {
    try {
      final directory = await getApplicationSupportDirectory();
      final file = File('${directory.path}/guomu-crash.log');
      await file.writeAsString(
        '${DateTime.now().toIso8601String()} [$kind]\n$text\n\n',
        mode: FileMode.append,
        flush: true,
      );
    } catch (error) {
      debugPrint('Guomu crash log unavailable: $error');
    }
  }());
}

class _GuomuErrorCard extends StatelessWidget {
  const _GuomuErrorCard({required this.message});

  final String message;

  @override
  Widget build(BuildContext context) {
    return Directionality(
      textDirection: TextDirection.ltr,
      child: Container(
        color: const Color(0xFF070B16),
        alignment: Alignment.center,
        padding: const EdgeInsets.all(24),
        child: Text(
          '页面渲染遇到问题：\n$message',
          textAlign: TextAlign.center,
          style: const TextStyle(
            color: Color(0xFFD98A8A),
            fontSize: 16,
            height: 1.5,
          ),
        ),
      ),
    );
  }
}

class _GuomuBootstrapApp extends StatefulWidget {
  const _GuomuBootstrapApp();

  @override
  State<_GuomuBootstrapApp> createState() => _GuomuBootstrapAppState();
}

class _GuomuBootstrapAppState extends State<_GuomuBootstrapApp> {
  SharedPreferences? _preferences;
  bool? _tvMode;
  Object? _startupError;

  @override
  void initState() {
    super.initState();
    unawaited(_bootstrap());
  }

  Future<void> _bootstrap() async {
    if (_startupError != null && mounted) {
      setState(() => _startupError = null);
    }

    final tvMode = await _detectTvMode();
    if (!mounted) return;
    if (_tvMode != tvMode) setState(() => _tvMode = tvMode);
    await _syncHostTheme();
    if (mounted) setState(() {});
    await _configureSystemChrome(tvMode);

    try {
      final preferences = await SharedPreferences.getInstance().timeout(
        const Duration(seconds: 8),
      );
      if (!mounted) return;
      setState(() => _preferences = preferences);

      // Let the launch screen paint before optional plugins run.
      await WidgetsBinding.instance.endOfFrame;
      if (mounted) unawaited(_initializeDeferredServices(tvMode));
    } catch (error, stackTrace) {
      _recordCrash('startup', '$error\n$stackTrace');
      if (mounted) setState(() => _startupError = error);
    }
  }

  Future<void> _configureSystemChrome(bool tvMode) async {
    if (kIsWeb) return;
    try {
      if (tvMode) {
        // Living-room presentation: fixed landscape, no system bars. The host
        // window owns FLAG_KEEP_SCREEN_ON while this activity is in front.
        await SystemChrome.setPreferredOrientations([
          DeviceOrientation.landscapeLeft,
          DeviceOrientation.landscapeRight,
        ]).timeout(const Duration(seconds: 3));
        await SystemChrome.setEnabledSystemUIMode(
          SystemUiMode.immersiveSticky,
        ).timeout(const Duration(seconds: 3));
        SystemChrome.setSystemUIOverlayStyle(
          const SystemUiOverlayStyle(
            statusBarColor: Colors.transparent,
            statusBarIconBrightness: Brightness.light,
            systemNavigationBarColor: Colors.transparent,
            systemNavigationBarDividerColor: Colors.transparent,
          ),
        );
        return;
      }
      await SystemChrome.setPreferredOrientations([
        DeviceOrientation.portraitUp,
      ]).timeout(const Duration(seconds: 3));
      await SystemChrome.setEnabledSystemUIMode(
        SystemUiMode.edgeToEdge,
      ).timeout(const Duration(seconds: 3));
      SystemChrome.setSystemUIOverlayStyle(
        const SystemUiOverlayStyle(
          statusBarColor: Colors.transparent,
          statusBarIconBrightness: Brightness.light,
          systemNavigationBarColor: Colors.transparent,
          systemNavigationBarDividerColor: Colors.transparent,
        ),
      );
    } catch (error) {
      // Window styling must never prevent the app from reaching its first frame.
      debugPrint('Guomu system chrome initialization skipped: $error');
    }
  }

  Future<void> _initializeDeferredServices(bool tvMode) async {
    if (kIsWeb) return;
    try {
      await HgNotificationService.initialize().timeout(
        const Duration(seconds: 8),
      );
      // A TV box has no notification surface to grant; skip the prompt there.
      if (!tvMode) {
        await HgNotificationService.requestPermissions().timeout(
          const Duration(seconds: 20),
        );
      }
    } catch (error) {
      debugPrint('Guomu notification initialization skipped: $error');
    }
    try {
      await HgBackgroundWorker.initialize().timeout(
        const Duration(seconds: 10),
      );
      await HgBackgroundWorker.syncSchedule().timeout(
        const Duration(seconds: 10),
      );
    } catch (error) {
      debugPrint('Guomu background worker initialization skipped: $error');
    }
  }

  @override
  Widget build(BuildContext context) {
    final preferences = _preferences;
    final tvMode = _tvMode;
    if (preferences != null && tvMode != null) {
      return GuomuApp(preferences: preferences, tvMode: tvMode);
    }
    return _GuomuLaunchApp(
      failed: _startupError != null,
      onRetry: () => unawaited(_bootstrap()),
    );
  }
}

class _GuomuLaunchApp extends StatelessWidget {
  const _GuomuLaunchApp({required this.failed, required this.onRetry});

  final bool failed;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: '红果TV',
      debugShowCheckedModeBanner: false,
      theme: buildHgTheme(Brightness.light),
      darkTheme: buildHgTheme(Brightness.dark),
      themeMode: ThemeMode.dark,
      home: Scaffold(
        backgroundColor: const Color(0xFF070B16),
        body: SafeArea(
          child: Center(
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 32),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  // 内嵌在红果窗口里，启动页也只留一句状态：不再出现果幕自己的
                  // logo 与英文品牌名，避免「又打开了一个 App」的观感。
                  Text(
                    failed ? '本地数据初始化失败' : '正在准备内容…',
                    textAlign: TextAlign.center,
                    style: const TextStyle(
                      color: Color(0x99FFFFFF),
                      fontSize: 14,
                      fontWeight: FontWeight.w500,
                    ),
                  ),
                  const SizedBox(height: 28),
                  if (failed)
                    FilledButton(
                      onPressed: onRetry,
                      style: FilledButton.styleFrom(
                        backgroundColor: const Color(0xFF5EEAD4),
                        foregroundColor: const Color(0xFF04121A),
                        padding: const EdgeInsets.symmetric(
                          horizontal: 28,
                          vertical: 14,
                        ),
                      ),
                      child: const Text('重新加载'),
                    )
                  else
                    const SizedBox(
                      width: 22,
                      height: 22,
                      child: CircularProgressIndicator(
                        color: Color(0xFF5EEAD4),
                        strokeWidth: 2.4,
                      ),
                    ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
