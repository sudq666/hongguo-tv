import 'package:flutter/foundation.dart';

/// 内嵌 TV 场景不使用后台周期调度；保留对外接口为空实现，调用点无需改动。
@pragma('vm:entry-point')
void hgBackgroundDispatcher() {}

abstract final class HgBackgroundWorker {
  static Future<void> initialize() async {
    if (kIsWeb) return;
    // 空实现：不注册任何后台任务。
  }

  static Future<void> syncSchedule() async {
    if (kIsWeb) return;
    // 空实现：不注册/取消周期任务。
  }
}
