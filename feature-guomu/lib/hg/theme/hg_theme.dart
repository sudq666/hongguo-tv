import 'package:flutter/cupertino.dart' show CupertinoPageTransitionsBuilder;
import 'package:flutter/material.dart';

/// 运行时主题令牌。
///
/// 默认值与红果宿主的「深色」主题一致；内嵌进宿主后由 `com.guomu.huangguo/tv`
/// 通道的 `getHostTheme` 覆盖成红果「外观」里当前生效的强调色/副色与深浅，
/// 这样果幕的焦点色、选中态与红果设置保持同一套，不在模块内写死青色。
abstract final class HgPalette {
  static Color accent = const Color(0xFF5EEAD4);
  static Color accent2 = const Color(0xFF7C8CFF);
  static bool isDark = true;

  /// 宿主外观变化后同步（每次进入内嵌页都会重新拉一次）。
  static void apply({Color? accent, Color? accent2, bool? dark}) {
    if (accent != null) HgPalette.accent = accent;
    if (accent2 != null) HgPalette.accent2 = accent2;
    if (dark != null) HgPalette.isDark = dark;
  }

  /// 弹层底：和红果宿主的弹层是同一种玻璃（深色 80% 墨底、浅色 94% 白底）。
  /// 之前弹窗写死 #1C1C1E / 纯白，既不跟主题也不跟宿主的通透度，看着像一块死色板。
  static Color get modalFill =>
      isDark ? const Color(0xCC0B0F19) : const Color(0xF0FFFFFF);

  /// 弹层描边：主题色淡边；主题色本身是白（玻璃/白档）时退回中性细边，避免又变成白框。
  static Color get modalRim {
    final c = accent;
    final white = c.r > 0.87 && c.g > 0.87 && c.b > 0.87;
    if (white) {
      return isDark
          ? const Color(0x1FFFFFFF)
          : const Color(0x0F101A30);
    }
    return c.withValues(alpha: isDark ? 0.26 : 0.20);
  }
}

abstract final class HgColors {
  // 统一外观：与红果宿主同一套令牌（底色 #070B16 / 字 #EEF3FF / 主题色青 #5EEAD4 → 靛 #7C8CFF）。
  // 主题色走 HgPalette 运行时值，默认即宿主深色主题那一套。
  static Color get orange => HgPalette.accent;
  static Color get orangeSoft => HgPalette.accent2;
  static const gold = Color(0xFFFFC740);
  static const lavender = Color(0xFF94A3C4);
  static const ink = Color(0xFF0E1728);
  static const mutedInk = Color(0xFF5B6B8C);
  static const night = Color(0xFF070B16);
  static const nightSurface = Color(0xFF121826);
  static const paper = Color(0xFFE9EEFB);
  static const paperSurface = Color(0xFFFFFFFF);
  static const line = Color(0xFFDDE3F2);
}

ThemeData buildHgTheme(Brightness brightness) {
  final dark = brightness == Brightness.dark;
  final scheme = ColorScheme.fromSeed(
    seedColor: HgColors.orange,
    brightness: brightness,
    primary: HgColors.orange,
    secondary: dark ? const Color(0xFFE7E7E7) : HgColors.ink,
    surface: dark ? const Color(0x0EFFFFFF) : HgColors.paperSurface,
  );
  final onSurface = dark ? const Color(0xFFEEF3FF) : HgColors.ink;
  final muted = dark ? const Color(0xFF94A3C4) : HgColors.mutedInk;
  final outline = dark ? const Color(0xFF232A3A) : HgColors.line;
  final textTheme = ThemeData(brightness: brightness).textTheme.apply(
    fontFamily: 'GuomuLatin',
    bodyColor: onSurface,
    displayColor: onSurface,
    fontFamilyFallback: const ['GuomuCJK'],
  );
  final roundedCard = RoundedRectangleBorder(
    borderRadius: BorderRadius.circular(18),
  );

  return ThemeData(
    useMaterial3: true,
    brightness: brightness,
    fontFamily: 'GuomuLatin',
    fontFamilyFallback: const ['GuomuCJK'],
    colorScheme: scheme.copyWith(
      surface: dark ? const Color(0x0EFFFFFF) : HgColors.paperSurface,
      onSurface: onSurface,
      outline: outline,
      outlineVariant: outline.withValues(alpha: 0.7),
      // 内嵌红果主窗口：深色各级表面对齐宿主薄膜令牌，整页低表面透明透出壁纸，
      // 卡片/悬浮面用白 5.5%~12% 薄膜；浅色仍走原实色，避免对比失控。
      surfaceContainer: dark
          ? const Color(0x0EFFFFFF)
          : const Color(0xFFF5F5F6),
      surfaceContainerLow: dark
          ? Colors.transparent
          : const Color(0xFFFAFAFB),
      surfaceContainerHigh: dark
          ? const Color(0x1AFFFFFF)
          : const Color(0xFFEFEFF1),
      surfaceContainerHighest: dark
          ? const Color(0x1FFFFFFF)
          : const Color(0xFFE8E8EB),
    ),
    // 内嵌红果主窗口：根背景透明，透出宿主最底层壁纸；面板卡片各自显式半透薄膜。
    scaffoldBackgroundColor: Colors.transparent,
    canvasColor: Colors.transparent,
    hoverColor: Colors.transparent,
    focusColor: Colors.transparent,
    highlightColor: Colors.transparent,
    splashColor: Colors.transparent,
    splashFactory: NoSplash.splashFactory,
    iconButtonTheme: IconButtonThemeData(
      style: ButtonStyle(
        overlayColor: WidgetStateProperty.resolveWith((states) {
          if (states.contains(WidgetState.pressed)) {
            return onSurface.withValues(alpha: 0.08);
          }
          return null;
        }),
        splashFactory: NoSplash.splashFactory,
      ),
    ),
    textTheme: textTheme.copyWith(
      displaySmall: textTheme.displaySmall?.copyWith(
        fontWeight: FontWeight.w800,
        letterSpacing: -0.9,
      ),
      headlineMedium: textTheme.headlineMedium?.copyWith(
        fontWeight: FontWeight.w800,
        letterSpacing: -0.7,
      ),
      titleLarge: textTheme.titleLarge?.copyWith(
        fontWeight: FontWeight.w700,
        letterSpacing: -0.3,
      ),
      titleMedium: textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w700),
      bodyMedium: textTheme.bodyMedium?.copyWith(height: 1.55),
      labelLarge: textTheme.labelLarge?.copyWith(fontWeight: FontWeight.w700),
    ),
    appBarTheme: AppBarTheme(
      backgroundColor: Colors.transparent,
      foregroundColor: onSurface,
      elevation: 0,
      scrolledUnderElevation: 0,
      centerTitle: false,
      titleTextStyle: textTheme.titleLarge?.copyWith(
        color: onSurface,
        fontWeight: FontWeight.w700,
      ),
    ),
    cardTheme: CardThemeData(
      color: dark ? const Color(0x0EFFFFFF) : HgColors.paperSurface,
      elevation: 0,
      margin: EdgeInsets.zero,
      shape: roundedCard,
      clipBehavior: Clip.antiAlias,
    ),
    inputDecorationTheme: InputDecorationTheme(
      filled: true,
      fillColor: dark ? const Color(0x1AFFFFFF) : const Color(0xFFF2F2F3),
      hintStyle: TextStyle(color: muted, fontSize: 13),
      contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 13),
      prefixIconColor: muted,
      suffixIconColor: muted,
      border: OutlineInputBorder(
        borderRadius: BorderRadius.circular(12),
        borderSide: BorderSide.none,
      ),
      enabledBorder: OutlineInputBorder(
        borderRadius: BorderRadius.circular(12),
        borderSide: BorderSide.none,
      ),
      focusedBorder: OutlineInputBorder(
        borderRadius: BorderRadius.circular(12),
        borderSide: BorderSide(
          color: dark ? Colors.white : HgColors.ink,
          width: 1.2,
        ),
      ),
      errorBorder: OutlineInputBorder(
        borderRadius: BorderRadius.circular(12),
        borderSide: BorderSide(color: scheme.error),
      ),
    ),
    filledButtonTheme: FilledButtonThemeData(
      style:
          FilledButton.styleFrom(
            minimumSize: const Size(0, 52),
            padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 14),
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(12),
            ),
            textStyle: textTheme.labelLarge?.copyWith(
              fontWeight: FontWeight.w700,
              fontSize: 15,
            ),
          ).copyWith(
            overlayColor: const WidgetStatePropertyAll(Colors.transparent),
          ),
    ),
    outlinedButtonTheme: OutlinedButtonThemeData(
      style:
          OutlinedButton.styleFrom(
            minimumSize: const Size(0, 50),
            side: BorderSide(color: outline),
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(12),
            ),
            textStyle: textTheme.labelLarge?.copyWith(
              fontWeight: FontWeight.w600,
            ),
          ).copyWith(
            overlayColor: const WidgetStatePropertyAll(Colors.transparent),
          ),
    ),
    textButtonTheme: TextButtonThemeData(
      style:
          TextButton.styleFrom(
            foregroundColor: dark ? Colors.white : HgColors.ink,
            textStyle: textTheme.labelLarge?.copyWith(
              fontWeight: FontWeight.w600,
            ),
          ).copyWith(
            overlayColor: const WidgetStatePropertyAll(Colors.transparent),
          ),
    ),
    chipTheme: ChipThemeData(
      backgroundColor: dark ? const Color(0x1AFFFFFF) : const Color(0xFFF3F3F4),
      side: BorderSide.none,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(10)),
      labelStyle: textTheme.labelMedium?.copyWith(
        color: onSurface,
        fontSize: 12,
        fontWeight: FontWeight.w600,
      ),
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
    ),
    navigationBarTheme: NavigationBarThemeData(
      height: 62,
      elevation: 0,
      backgroundColor: dark ? const Color(0xF2161616) : Colors.white,
      indicatorColor: Colors.transparent,
      labelTextStyle: WidgetStateProperty.resolveWith((states) {
        final selected = states.contains(WidgetState.selected);
        return textTheme.labelSmall?.copyWith(
          fontSize: 11,
          fontWeight: selected ? FontWeight.w700 : FontWeight.w500,
          color: selected ? HgColors.orange : muted,
        );
      }),
      iconTheme: WidgetStateProperty.resolveWith((states) {
        final selected = states.contains(WidgetState.selected);
        return IconThemeData(
          size: 23,
          color: selected ? HgColors.orange : muted,
        );
      }),
    ),
    bottomSheetTheme: BottomSheetThemeData(
      backgroundColor: HgPalette.modalFill,
      modalBackgroundColor: HgPalette.modalFill,
      surfaceTintColor: Colors.transparent,
      dragHandleColor: dark ? const Color(0xFF5A5A5E) : const Color(0xFFD2D2D7),
      dragHandleSize: const Size(38, 4),
      shape: RoundedRectangleBorder(
        borderRadius: const BorderRadius.vertical(top: Radius.circular(24)),
        side: BorderSide(color: HgPalette.modalRim, width: 0.6),
      ),
      showDragHandle: false,
    ),
    dialogTheme: DialogThemeData(
      backgroundColor: HgPalette.modalFill,
      surfaceTintColor: Colors.transparent,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(20),
        side: BorderSide(color: HgPalette.modalRim, width: 0.6),
      ),
    ),
    snackBarTheme: SnackBarThemeData(
      behavior: SnackBarBehavior.floating,
      backgroundColor: dark ? const Color(0xFFF0EDE7) : HgColors.ink,
      contentTextStyle: TextStyle(color: dark ? HgColors.ink : Colors.white),
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
      insetPadding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
    ),
    progressIndicatorTheme: ProgressIndicatorThemeData(
      color: HgColors.orange,
    ),
    dividerTheme: DividerThemeData(
      color: outline.withValues(alpha: 0.8),
      thickness: 0.5,
      space: 0.5,
    ),
    scrollbarTheme: ScrollbarThemeData(
      thumbColor: WidgetStatePropertyAll(muted.withValues(alpha: 0.35)),
      radius: const Radius.circular(100),
      thickness: const WidgetStatePropertyAll(3),
    ),
    pageTransitionsTheme: const PageTransitionsTheme(
      builders: {
        // Some Android 14 OEM builds freeze after a system edge-back gesture
        // when Flutter's predictive-back snapshot path is enabled. Keep the
        // stable route transition and use the legacy back dispatcher instead.
        TargetPlatform.android: FadeForwardsPageTransitionsBuilder(),
        TargetPlatform.iOS: CupertinoPageTransitionsBuilder(),
        TargetPlatform.macOS: CupertinoPageTransitionsBuilder(),
        TargetPlatform.windows: FadeForwardsPageTransitionsBuilder(),
        TargetPlatform.linux: FadeForwardsPageTransitionsBuilder(),
      },
    ),
  );
}

extension HgThemeContext on BuildContext {
  Color get hgSurface => Theme.of(this).colorScheme.surface;
  Color get hgSurfaceLow => Theme.of(this).colorScheme.surfaceContainerLow;
  Color get hgSurfaceMuted => Theme.of(this).colorScheme.surfaceContainer;
  Color get hgSurfaceHigh => Theme.of(this).colorScheme.surfaceContainerHigh;
  Color get hgOnSurface => Theme.of(this).colorScheme.onSurface;
  Color get hgMuted =>
      Theme.of(this).colorScheme.onSurface.withValues(alpha: 0.48);
  Color get hgSubtle =>
      Theme.of(this).colorScheme.onSurface.withValues(alpha: 0.34);
  Color get hgLine => Theme.of(this).colorScheme.outlineVariant;
}
