import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../hg/models/hg_models.dart';
import '../hg/theme/hg_theme.dart';
import '../hg/widgets/secure_cover.dart';

/// 果幕 TV 外观令牌：直接对齐红果宿主（StarScout tv.css）的一套值，
/// 三套界面内嵌进同一个红果后必须像同一个应用：底色 #070B16、面板白 5.5%~10% 薄膜、
/// 字 #EEF3FF / #94A3C4。
const Color kTvBg = Color(0xFF070B16);
// 面板薄膜：白 5.5% 叠壁纸；聚焦 raised 白 10%；描边白 12%。
// 宿主「外观主题」切浅色时这些令牌一律翻成"黑薄膜/深字"，否则白字压浅底会糊成一片。
Color get kTvSurface =>
    HgPalette.isDark ? const Color(0x0EFFFFFF) : const Color(0x0D000000);
Color get kTvSurfaceHigh =>
    HgPalette.isDark ? const Color(0x1AFFFFFF) : const Color(0x14000000);
// 弹窗底：和宿主弹层同一块玻璃（深色 80% 墨、浅色 94% 白）。
// 弹窗不能沿用面板薄膜，否则后面的页面内容会透上来，看着既不像弹窗也不跟主题。
Color get kTvModal => HgPalette.modalFill;
// 主题色/副色不写死：跟宿主「外观」里当前生效的强调色，见 HgPalette。
Color get kTvOrange => HgPalette.accent;
Color get kTvOrangeSoft => HgPalette.accent2;
Color get kTvText =>
    HgPalette.isDark ? const Color(0xFFEEF3FF) : const Color(0xFF0E1728);
Color get kTvMuted =>
    HgPalette.isDark ? const Color(0xFF94A3C4) : const Color(0xFF5B6B8C);
Color get kTvLine =>
    HgPalette.isDark ? const Color(0x1FFFFFFF) : const Color(0x14000000);
// 焦点块上的字：与宿主 TvStyle.onAccent 同一个深墨色，主题色亮块上永远用它，不用白字。
const Color kTvOnAccent = Color(0xFF04121A);
// 焦点柔光强度：深色 .30 / 浅色 .22，和宿主 6dp halo 一致。
double get kTvGlow => HgPalette.isDark ? 0.30 : 0.22;

/// 半透薄膜叠加：深色叠白，浅色叠黑（透明度减半，避免在浅壁上发脏）。
Color kTvFilm(double alpha) => HgPalette.isDark
    ? Colors.white.withValues(alpha: alpha)
    : Colors.black.withValues(alpha: alpha * 0.5);

/// A remote-friendly press target. It owns focus, shows a strong focus state,
/// and activates on OK / Enter / Space / gamepad A.
class TvFocusable extends StatefulWidget {
  const TvFocusable({
    super.key,
    required this.builder,
    this.onTap,
    this.autofocus = false,
    this.focusNode,
  });

  final Widget Function(BuildContext context, bool focused) builder;
  final VoidCallback? onTap;
  final bool autofocus;
  final FocusNode? focusNode;

  @override
  State<TvFocusable> createState() => _TvFocusableState();
}

class _TvFocusableState extends State<TvFocusable> {
  bool _focused = false;

  void _activate() {
    if (widget.onTap == null) return;
    widget.onTap!.call();
  }

  @override
  Widget build(BuildContext context) {
    final enabled = widget.onTap != null;
    return FocusableActionDetector(
      enabled: enabled,
      autofocus: widget.autofocus,
      focusNode: widget.focusNode,
      mouseCursor: enabled
          ? SystemMouseCursors.click
          : SystemMouseCursors.basic,
      shortcuts: const <ShortcutActivator, Intent>{
        SingleActivator(LogicalKeyboardKey.select): ActivateIntent(),
        SingleActivator(LogicalKeyboardKey.gameButtonA): ActivateIntent(),
        SingleActivator(LogicalKeyboardKey.enter): ActivateIntent(),
        SingleActivator(LogicalKeyboardKey.numpadEnter): ActivateIntent(),
        SingleActivator(LogicalKeyboardKey.space): ActivateIntent(),
      },
      actions: <Type, Action<Intent>>{
        ActivateIntent: CallbackAction<ActivateIntent>(
          onInvoke: (_) {
            _activate();
            return null;
          },
        ),
      },
      onFocusChange: (value) {
        if (mounted && value != _focused) setState(() => _focused = value);
      },
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTap: widget.onTap,
        child: widget.builder(context, _focused),
      ),
    );
  }
}

class TvBrand extends StatelessWidget {
  const TvBrand({super.key, this.compact = false});

  final bool compact;

  @override
  Widget build(BuildContext context) {
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Container(
          width: compact ? 30 : 34,
          height: compact ? 30 : 34,
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(10),
            gradient: LinearGradient(
              begin: Alignment.topLeft,
              end: Alignment.bottomRight,
              colors: [kTvOrange, kTvOrangeSoft],
            ),
            boxShadow: [
              BoxShadow(
                color: kTvOrange.withValues(alpha: 0.32),
                blurRadius: 16,
                offset: const Offset(0, 4),
              ),
            ],
          ),
          child: Icon(
            Icons.play_arrow_rounded,
            // 主题色实底配深墨字（与红果焦点态一套规则）。
            color: const Color(0xFF04121A),
            size: compact ? 22 : 26,
          ),
        ),
        const SizedBox(width: 9),
        Text(
          '果幕',
          style: TextStyle(
            color: kTvText,
            fontSize: compact ? 21 : 24,
            fontWeight: FontWeight.w900,
            letterSpacing: 1.2,
            decoration: TextDecoration.none,
          ),
        ),
        if (!compact) ...[
          const SizedBox(width: 7),
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
            decoration: BoxDecoration(
              color: kTvOrange.withValues(alpha: 0.16),
              borderRadius: BorderRadius.circular(5),
              border: Border.all(color: kTvOrange.withValues(alpha: 0.55)),
            ),
            child: Text(
              'TV',
              style: TextStyle(
                color: kTvOrangeSoft,
                fontSize: 10,
                fontWeight: FontWeight.w800,
                letterSpacing: 1,
                height: 1.25,
              ),
            ),
          ),
        ],
      ],
    );
  }
}

class TvPosterCard extends StatelessWidget {
  const TvPosterCard({
    super.key,
    required this.item,
    required this.onTap,
    this.autofocus = false,
    this.width = 150,
  });

  final HgVideoCard item;
  final VoidCallback onTap;
  final bool autofocus;
  final double width;

  @override
  Widget build(BuildContext context) {
    final badge = item.badge.isNotEmpty
        ? item.badge
        : item.isOriginal
            ? '原创'
            : item.isHot
                ? '热播'
                : '';
    return TvFocusable(
      autofocus: autofocus,
      onTap: onTap,
      builder: (context, focused) {
        return AnimatedScale(
          scale: focused ? 1.045 : 1,
          duration: const Duration(milliseconds: 140),
          curve: Curves.easeOutCubic,
          child: AnimatedContainer(
            duration: const Duration(milliseconds: 140),
            width: width,
            padding: const EdgeInsets.all(4),
            decoration: BoxDecoration(
              color: focused ? kTvSurfaceHigh : Colors.transparent,
              borderRadius: BorderRadius.circular(15),
              border: Border.all(
                color: focused
                    ? kTvOrange.withValues(alpha: 0.80)
                    : Colors.transparent,
                width: 2.5,
              ),
              boxShadow: focused
                  ? [
                      BoxShadow(
                        color: kTvOrange.withValues(alpha: kTvGlow * 0.75),
                        blurRadius: 16,
                        spreadRadius: 2,
                      ),
                    ]
                  : const [],
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisSize: MainAxisSize.min,
              children: [
                ClipRRect(
                  borderRadius: BorderRadius.circular(10),
                  child: SizedBox(
                    width: width - 8,
                    height: (width - 8) * 1.22,
                    child: Stack(
                      fit: StackFit.expand,
                      children: [
                        HgCoverImage(url: item.cover, title: item.title),
                        Positioned(
                          left: 0,
                          right: 0,
                          bottom: 0,
                          child: Container(
                            padding: const EdgeInsets.fromLTRB(8, 22, 8, 7),
                            decoration: BoxDecoration(
                              gradient: LinearGradient(
                                begin: Alignment.topCenter,
                                end: Alignment.bottomCenter,
                                colors: [
                                  Colors.transparent,
                                  Colors.black.withValues(alpha: 0.82),
                                ],
                              ),
                            ),
                            child: Text(
                              item.episodeLabel,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: TextStyle(
                                color: kTvText,
                                fontSize: 11.5,
                                fontWeight: FontWeight.w700,
                                height: 1.2,
                              ),
                            ),
                          ),
                        ),
                        if (badge.isNotEmpty)
                          Positioned(
                            left: 7,
                            top: 7,
                            child: Container(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 6,
                                vertical: 2,
                              ),
                              decoration: BoxDecoration(
                                // 角标一律红底白字（原创 / 热播同款），不跟主题色走：
                                // 主题色选到「白 / 玻璃」时会变成白底白字，整条角标看不见。
                                color: const Color(0xFFE53935),
                                borderRadius: BorderRadius.circular(5),
                              ),
                              child: Text(
                                badge,
                                style: const TextStyle(
                                  color: Colors.white,
                                  fontSize: 10,
                                  fontWeight: FontWeight.w800,
                                  height: 1.2,
                                ),
                              ),
                            ),
                          ),
                        if (item.score > 0)
                          Positioned(
                            right: 7,
                            top: 7,
                            child: Container(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 6,
                                vertical: 2,
                              ),
                              decoration: BoxDecoration(
                                color: Colors.black.withValues(alpha: 0.68),
                                borderRadius: BorderRadius.circular(5),
                              ),
                              child: Row(
                                mainAxisSize: MainAxisSize.min,
                                children: [
                                  const Icon(
                                    Icons.star_rounded,
                                    color: Color(0xFFFFD166),
                                    size: 11,
                                  ),
                                  const SizedBox(width: 2),
                                  Text(
                                    item.score.toStringAsFixed(1),
                                    style: TextStyle(
                                      color: kTvText,
                                      fontSize: 10,
                                      fontWeight: FontWeight.w700,
                                      height: 1.2,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ),
                      ],
                    ),
                  ),
                ),
                const SizedBox(height: 7),
                Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 3),
                  child: Text(
                    item.title,
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                    style: TextStyle(
                      color: focused ? kTvText : kTvText,
                      fontSize: 13.5,
                      fontWeight: focused ? FontWeight.w800 : FontWeight.w600,
                      height: 1.22,
                      decoration: TextDecoration.none,
                    ),
                  ),
                ),
                const SizedBox(height: 3),
              ],
            ),
          ),
        );
      },
    );
  }
}

class TvActionButton extends StatelessWidget {
  const TvActionButton({
    super.key,
    required this.label,
    required this.icon,
    required this.onTap,
    this.autofocus = false,
    this.primary = true,
    this.focusNode,
  });

  final String label;
  final IconData icon;
  final VoidCallback? onTap;
  final bool autofocus;
  final bool primary;
  final FocusNode? focusNode;

  @override
  Widget build(BuildContext context) {
    return TvFocusable(
      autofocus: autofocus,
      focusNode: focusNode,
      onTap: onTap,
      builder: (context, focused) {
        // 焦点语言对齐宿主：未聚焦是淡底薄边，聚焦整块点亮成主题色渐变 + 深墨字 + 同色柔光。
        final lit = primary || focused;
        final fg = focused ? kTvOnAccent : (primary ? kTvOrange : kTvText);
        return AnimatedScale(
          scale: focused ? 1.04 : 1,
          duration: const Duration(milliseconds: 130),
          curve: Curves.easeOutCubic,
          child: AnimatedContainer(
            duration: const Duration(milliseconds: 130),
            padding: const EdgeInsets.symmetric(horizontal: 22, vertical: 12),
            decoration: BoxDecoration(
              gradient: lit
                  ? LinearGradient(
                      colors: focused
                          ? [kTvOrange, kTvOrangeSoft]
                          : [
                              kTvOrange.withValues(alpha: 0.26),
                              kTvOrangeSoft.withValues(alpha: 0.26),
                            ],
                      begin: Alignment.centerLeft,
                      end: Alignment.centerRight,
                    )
                  : null,
              color: lit ? null : kTvSurfaceHigh,
              borderRadius: BorderRadius.circular(12),
              border: Border.all(
                color: focused
                    ? Colors.transparent
                    : (primary ? kTvOrange.withValues(alpha: 0.55) : kTvLine),
                width: 1,
              ),
              boxShadow: focused
                  ? [
                      BoxShadow(
                        color: kTvOrange.withValues(alpha: kTvGlow),
                        blurRadius: 16,
                        spreadRadius: 2,
                      ),
                    ]
                  : const [],
            ),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                Icon(icon, color: fg, size: 21),
                const SizedBox(width: 8),
                Text(
                  label,
                  style: TextStyle(
                    color: fg,
                    fontSize: 15.5,
                    fontWeight: FontWeight.w800,
                    letterSpacing: 0.2,
                    height: 1.25,
                    decoration: TextDecoration.none,
                  ),
                ),
              ],
            ),
          ),
        );
      },
    );
  }
}

class TvChip extends StatelessWidget {
  const TvChip({
    super.key,
    required this.label,
    required this.onTap,
    this.selected = false,
    this.autofocus = false,
  });

  final String label;
  final VoidCallback onTap;
  final bool selected;
  final bool autofocus;

  @override
  Widget build(BuildContext context) {
    return TvFocusable(
      autofocus: autofocus,
      onTap: onTap,
      builder: (context, focused) {
        return AnimatedScale(
          scale: focused ? 1.06 : 1,
          duration: const Duration(milliseconds: 120),
          curve: Curves.easeOutCubic,
          child: AnimatedContainer(
            duration: const Duration(milliseconds: 120),
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 9),
            decoration: BoxDecoration(
              gradient: focused
                  ? LinearGradient(
                      colors: [kTvOrange, kTvOrangeSoft],
                      begin: Alignment.centerLeft,
                      end: Alignment.centerRight,
                    )
                  : null,
              color: focused
                  ? null
                  : selected
                      ? kTvOrange.withValues(alpha: 0.20)
                      : kTvSurfaceHigh,
              borderRadius: BorderRadius.circular(22),
              border: Border.all(
                color: focused
                    ? Colors.transparent
                    : (selected ? kTvOrange.withValues(alpha: 0.70) : kTvLine),
                width: 1.2,
              ),
              boxShadow: focused
                  ? [
                      BoxShadow(
                        color: kTvOrange.withValues(alpha: kTvGlow),
                        blurRadius: 14,
                        spreadRadius: 2,
                      ),
                    ]
                  : const [],
            ),
            child: Text(
              label,
              style: TextStyle(
                color: focused
                    ? kTvOnAccent
                    : (selected ? kTvOrange : kTvText),
                fontSize: 13.5,
                fontWeight: selected || focused
                    ? FontWeight.w800
                    : FontWeight.w600,
                height: 1.2,
                decoration: TextDecoration.none,
              ),
            ),
          ),
        );
      },
    );
  }
}

class TvLoading extends StatelessWidget {
  const TvLoading({super.key, this.message = '正在加载果幕内容…'});

  final String message;

  @override
  Widget build(BuildContext context) {
    return Center(
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          SizedBox(
            width: 30,
            height: 30,
            child: CircularProgressIndicator(
              strokeWidth: 3,
              color: kTvOrange,
              backgroundColor: kTvLine,
            ),
          ),
          const SizedBox(height: 14),
          Text(
            message,
            style: TextStyle(
              color: kTvMuted,
              fontSize: 14,
              fontWeight: FontWeight.w600,
              decoration: TextDecoration.none,
            ),
          ),
        ],
      ),
    );
  }
}

String tvErrorText(Object? error) {
  final raw = error?.toString() ?? '未知错误';
  final clean = raw
      .replaceFirst('HgApiException: ', '')
      .replaceFirst('Exception: ', '')
      .replaceFirst('StateError: ', '');
  if (clean.length > 120) return '${clean.substring(0, 120)}…';
  return clean;
}

class TvError extends StatelessWidget {
  const TvError({
    super.key,
    required this.message,
    required this.onRetry,
    this.autofocusRetry = true,
  });

  final String message;
  final VoidCallback onRetry;
  final bool autofocusRetry;

  @override
  Widget build(BuildContext context) {
    return Center(
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 560),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Container(
              width: 52,
              height: 52,
              decoration: BoxDecoration(
                color: kTvOrange.withValues(alpha: 0.14),
                shape: BoxShape.circle,
              ),
              child: Icon(
                Icons.wifi_tethering_error_rounded,
                color: kTvOrangeSoft,
                size: 28,
              ),
            ),
            const SizedBox(height: 14),
            Text(
              '内容暂时没加载出来',
              style: TextStyle(
                color: kTvText,
                fontSize: 20,
                fontWeight: FontWeight.w800,
                decoration: TextDecoration.none,
              ),
            ),
            const SizedBox(height: 8),
            Text(
              message,
              textAlign: TextAlign.center,
              maxLines: 3,
              overflow: TextOverflow.ellipsis,
              style: TextStyle(
                color: kTvMuted,
                fontSize: 13.5,
                height: 1.5,
                decoration: TextDecoration.none,
              ),
            ),
            const SizedBox(height: 20),
            TvActionButton(
              label: '重新加载',
              icon: Icons.refresh_rounded,
              onTap: onRetry,
              autofocus: autofocusRetry,
            ),
          ],
        ),
      ),
    );
  }
}
