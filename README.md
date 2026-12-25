<p align="center"><img src="docs/icon.svg" width="84" alt="冻结的雪花图标"></p>

<h1 align="center">冻结 · Freeze</h1>

<p align="center">保留最近任务里的应用，冻结不再使用的第三方应用。</p>

<p align="center">
  <a href="https://github.com/dingshaohuax/freeze/actions/workflows/android.yml"><img src="https://github.com/dingshaohuax/freeze/actions/workflows/android.yml/badge.svg" alt="Android 构建状态"></a>
</p>

冻结借助 [Dhizuku](https://github.com/iamr0s/Dhizuku) 的设备所有者委托，限制第三方应用在后台重新启动。它适合内存有限、希望减少后台活动的 Android 手机，无需 Root 或刷机。

**已验证的环境为初代 iQOO Neo、Android 10、vivo 抽屉桌面。** 最近任务解析依赖系统的诊断输出格式。其他机型、系统版本、分身和工作资料仍需单独验证。

正式版发布后，可在 [GitHub Releases](https://github.com/dingshaohuax/freeze/releases) 下载签名 APK 和 SHA-256 校验文件。

## 怎么用

| 操作 | 结果 |
| --- | --- |
| 保留最近任务卡片 | 冻结会跳过该应用。系统仍可能自行回收进程 |
| 划掉最后一张卡片 | 应用离开前台且连续两次检查通过后，冻结会停止该应用 |
| 点击灰色雪花图标 | 解冻并打开，原位置的图标恢复彩色 |
| 打开应用右侧的开关 | 加入白名单，已冻结的应用会解冻 |
| 关闭顶部总开关 | 解冻由本工具冻结的全部应用，保留白名单和彩色快捷方式 |

**冻结会中断应用运行，未保存的内容可能丢失。** 请先把需要持续接收消息、来电、闹钟、导航或后台播放的应用加入白名单，再开启总开关。开启后，新装的第三方应用默认纳入管理。

## 首次配置

1. 在自己的设备上按 [Dhizuku 项目说明](https://github.com/iamr0s/Dhizuku) 完成设备所有者配置。打开「冻结 → 设置 → Dhizuku 应用管理」，按提示授权。
2. 在「设置 → 最近任务访问」中核对权限。使用已授权的 ADB 连接目标手机，依次执行下面的命令。

   ```shell
   adb shell pm grant dev.local.ramreturn android.permission.DUMP
   adb shell pm grant dev.local.ramreturn android.permission.PACKAGE_USAGE_STATS
   adb shell cmd appops set dev.local.ramreturn GET_USAGE_STATS allow
   ```

3. 建议使用抽屉桌面，关闭系统自动向主屏幕添加应用图标。首次创建快捷方式时按桌面提示确认。未能确认可用图标的应用会暂缓冻结。
4. 在「全部」里设置白名单，或者点「批量」按名称、包名筛选并保存。开启「自动冻结」前核对弹出的管理范围。

诊断和使用情况访问权限范围较大。应用仅在本机核对前台和最近任务，不保存原始诊断输出，不申请网络权限。正常使用无需保持电脑连接。

## 常见情况

- **某个应用没有冻结**　先检查白名单、前台、最近任务中屏幕外的卡片，以及桌面是否已确认创建图标。锁屏期间会暂停判断。
- **图标丢失或颜色滞后**　点「修复图标」重新同步已有快捷方式，补建符合条件的缺失入口。点「更新应用」可重新扫描本机安装列表。
- **需要停用或卸载**　先关闭总开关，打开「设置」确认已冻结应用为零，再解除委托、清除数据或卸载。若仍有应用未解冻，先恢复授权并从设置页解冻。

## 从源码构建

使用 JDK 21、Android SDK Platform 36 和 Build Tools 36.0.0。可用 Android Studio 打开仓库根目录，或配置好 `JAVA_HOME` 与 `ANDROID_HOME` 后运行下列命令。仓库自带 Gradle Wrapper。

```sh
# Linux / macOS
./gradlew :check :app:assembleDebug :app:assembleRelease
```

```powershell
# Windows
.\build.bat
```

调试包在 `app/build/outputs/apk/debug/`，未签名发布包在 `app/build/outputs/apk/release/`。**调试签名无法覆盖已有的正式版**，请勿为了解决签名冲突直接卸载仍有冻结项的版本。

- [开发、测试和签名指南](docs/development.md)
- [配置签名与推送版本标签自动发布](docs/development.md#自动发布)
- [版本记录](CHANGELOG.md)
- [Dhizuku API 的 MIT 许可](app/src/main/assets/licenses/LICENSE-Dhizuku-API.txt)
