import 'dart:async';

import 'package:flutter/foundation.dart';

import '../models/hg_download_models.dart';

typedef HgNotificationTapHandler = Future<void> Function(String payload);

/// 内嵌 TV 场景：系统通知/后台提醒不随宿主下发，本服务保留对外接口为空实现，
/// 调用点无需改动；真正的追更/缓存状态在宿主界面内呈现。
abstract final class HgNotificationService {
  static final List<String> _pendingPayloads = <String>[];
  static HgNotificationTapHandler? _tapHandler;

  static Future<void> initialize() async {
    // 空实现：不初始化任何系统通知插件。
  }

  static void setTapHandler(HgNotificationTapHandler? handler) {
    _tapHandler = handler;
    if (handler == null || _pendingPayloads.isEmpty) return;
    final pending = List<String>.from(_pendingPayloads);
    _pendingPayloads.clear();
    for (final payload in pending) {
      unawaited(_dispatchPayload(payload));
    }
  }

  static Future<void> _dispatchPayload(String payload) async {
    final handler = _tapHandler;
    if (handler == null) {
      if (!_pendingPayloads.contains(payload)) _pendingPayloads.add(payload);
      return;
    }
    try {
      await handler(payload);
    } catch (error) {
      debugPrint('Guomu notification payload handling skipped: $error');
    }
  }

  static Future<bool> requestPermissions() async => false;

  static Future<void> showDramaUpdate(
    HgDownloadTask task,
    int newEpisodes,
  ) async {}

  static Future<void> showOfflineReady(HgDownloadTask task) async {}

  static Future<void> showAnnouncement({
    required String id,
    required String title,
    required String body,
    required bool important,
  }) async {}

  static Future<void> showDownloadProgress(
    HgDownloadTask task, {
    required int episode,
    required int totalEpisodes,
    required double progress,
    required String state,
    required String speed,
    bool alert = false,
  }) async {}

  static Future<void> clearDownloadProgress(int videoId) async {}
}
