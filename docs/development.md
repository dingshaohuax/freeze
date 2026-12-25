# 开发与发布

## 本地环境

使用 JDK 21、Android SDK Platform 36、Build Tools 36.0.0 和 Platform Tools。Android Studio 直接打开仓库根目录。命令行使用 `JAVA_HOME` 和 `ANDROID_HOME`，或由 Android Studio 在本机生成 `local.properties`。该文件不会进入 Git。

- Gradle Wrapper 固定 Gradle 8.13，并校验发行包 SHA-256。Android Gradle Plugin 版本在根目录 `build.gradle` 中。
- `app/build.gradle` 统一定义应用 ID、版本号、SDK 和 Java 语言级别。Dhizuku API 2.8.0 要求使用 API 36 编译。应用面向已验证的 Android 10 环境，保留 minSdk 和 targetSdk 29。发行渠道为自行安装。
- `gradle/libs.versions.toml` 声明依赖。通过 Maven Central 获取 [Dhizuku API](https://github.com/iamr0s/Dhizuku-API)，随 APK 分发其 [MIT 许可](../app/src/main/assets/licenses/LICENSE-Dhizuku-API.txt)。

## 日常命令

| 用途 | Linux / macOS |
| --- | --- |
| 单独运行策略等纯逻辑测试 | `./gradlew :app:testDebugUnitTest` |
| 运行图标和名称测试 | `./gradlew :checks:icons:test :checks:names:test` |
| 全部测试与 Android Lint | `./gradlew :check` |
| 完整构建 | `./gradlew :check :app:assembleDebug :app:assembleRelease` |

Windows 上将 `./gradlew` 换成 `.\gradlew.bat`，或运行 `.\build.bat` 完成全部检查及打包。脚本也支持本机已有的 `.local/jdk-21*` 和 `.local/android-sdk`。初次构建需要联网获取依赖。

测试报告在各模块的 `build/reports/tests/`。Lint 报告在 `app/build/reports/lint-results-debug.html`。[Android 工作流](../.github/workflows/android.yml) 在推送至 main、创建 PR、手动运行时执行同一组任务，只保留报告和未签名的构建产物。只有推送正式版本标签才进入发布任务。

## 自动发布

### 首次配置签名

在[仓库的 Actions Secrets](https://github.com/dingshaohuax/freeze/settings/secrets/actions) 中创建以下两个 Repository secrets。沿用 2.1.2 的 PKCS#12 签名文件，密钥别名为 `ramreturn`，密钥和文件使用同一个口令。

| 名称 | 内容 |
| --- | --- |
| `FREEZE_KEYSTORE_BASE64` | 原始 `.p12` 文件的 Base64 编码 |
| `FREEZE_KEYSTORE_PASSWORD` | 该文件的口令原文 |

也可以用已登录的 [GitHub CLI](https://cli.github.com/manual/gh_secret_set) 在 PowerShell 中配置。先确认目标仓库，把两个示例路径换成仓库外的文件路径。命令通过标准输入传值，避免在命令历史中留下口令。

```powershell
$repo = 'dingshaohuax/freeze'
$key = 'D:\private\ramreturn.p12'
$passwordFile = 'D:\private\build-pass'
[Convert]::ToBase64String([IO.File]::ReadAllBytes($key)) | gh secret set FREEZE_KEYSTORE_BASE64 --repo $repo
if ($LASTEXITCODE) { throw '签名文件配置失败' }
Get-Content -LiteralPath $passwordFile -TotalCount 1 | gh secret set FREEZE_KEYSTORE_PASSWORD --repo $repo
if ($LASTEXITCODE) { throw '签名口令配置失败' }
```

Base64 可直接还原密钥文件，和口令一样需要保密。只给可信维护者工作流修改和标签推送权限。发布任务使用 GitHub 自带的短期令牌，无需另存个人访问令牌。

### 推送版本标签

确认要发布的提交已通过检查，在该提交上执行以下命令。示例版本为 `2.1.3`。

```sh
git tag v2.1.3
git push origin v2.1.3
```

- 标签格式为 `v主版本.次版本.修订号`，三段用十进制数字，不加前导零或预发布后缀。每次发布使用更高的新版本。主版本最大 2099，另两段最大 999。
- Gradle 从标签生成 `versionName` 和 `versionCode`。升级编号按 `主版本 × 1000000 + 次版本 × 1000 + 修订号` 计算，示例为 `2001003`。本地可用 `./gradlew -PfreezeTag=v2.1.3 :app:assembleRelease` 复现标签构建。未指定标签的日常构建沿用 2.1.2（11）。
- 测试、Lint 和构建通过后，独立发布任务取回同次构建的 APK 和元数据，核对版本，签名并比对 2.1.2 的公开证书指纹。随后通过 [GitHub CLI](https://cli.github.com/manual/gh_release_create) 生成发布说明，在 [Releases](https://github.com/dingshaohuax/freeze/releases) 中附上 `Freeze-2.1.3.apk` 和 `Freeze-2.1.3.apk.sha256`。
- 缺少签名配置、口令错误或证书不符时会停止发布。配置修好后，在原标签触发的 Actions 运行中重新运行失败的任务。若构建产物已过期，重新运行全部任务。手动发起的新运行只做检查和构建。

## 改动从哪里开始

下表中的文件均在 [应用源码目录](../app/src/main/java/dev/local/ramreturn) 中。

| 关注点 | 入口与约束 |
| --- | --- |
| 界面、批量设置 | `MainActivity`、`FreezePanel`、`WhiteEdit`。保存草稿和开启总开关前重新核对安装身份 |
| 最近任务 | `RecentReader` 只运行固定的诊断命令。`RecentParser` 只接受识别出的完整格式，优先使用系统可见任务列表 |
| 冻结决策 | `MonitorService` 负责串行采样和取消过期结果。`Policy` 负责新安装准入、两次采样和前台保护 |
| 授权与恢复 | `Delegate`、`Control`、`Freeze`。系统隐藏操作前保存恢复记录。只恢复由本工具隐藏且身份仍匹配的应用 |
| 快捷方式 | `IconJobs` 串行申请入口。`AppNames` 保护可读名称。`GrayPin` 和 `PinSync` 按最新状态重绘。`ThawActivity` 负责核验入口并解冻 |

### 需要保留的行为

- 不把诊断权限丢失、输出截断、用户不匹配或未知的前台状态解释为「所有应用均可冻结」。适配新系统时先为 `RecentParserTest` 添加匿名样例，覆盖正常、空列表、异常和多卡片场景。
- 白名单跟随包名。冻结记录与固定快捷方式同时绑定包名、UID 和首次安装时间，不能直接复用另一安装的记录。修改存储结构时须保留尚未恢复的记录。
- 仅管理当前主用户内符合条件的第三方应用。保护当前默认桌面、当前输入法、设备管理组件、Dhizuku 和工具自身。
- 图标创建请求发出后，需要再次确认固定成功。缺少打开入口时暂缓冻结。不要在桌面回调中直接执行冻结。
- `checks/icons` 和 `checks/names` 是隔离的 JVM 测试模块。`checks/build.gradle` 将真实的生产文件交给各自的测试编译任务，Android 替身和模拟数据只进入测试类路径。

## 发布前验证

1. 更新[版本记录](../CHANGELOG.md)，使用计划发布的标签版本完整构建并核对 APK 权限。保持包名与签名一致。
2. 在专用测试设备上，用可清理的样本验证前台保护、同包多卡片、移除最后一张卡片、白名单加入与移出、拒绝图标创建、重装与解冻。不要让个人资料进入测试样例或截图。
3. 冻结后检查进程、名称与灰色图标。点灰色图标并返回桌面，核对原位置恢复彩色。另测授权中断和恢复，确认关闭总开关后可解冻全部。
4. 若调整 targetSdk，单独验证包可见性、权限、前台服务、启动与通知、桌面回调和开机恢复。当前的两项特殊权限需要用户通过 ADB 明确授予。Lint 例外限于这两项声明和侧载版本的目标 SDK 检查。

## 本地签名

常规构建输出 `app/build/outputs/apk/release/app-release-unsigned.apk`。私钥、口令、签名后的文件均不放入版本管理。签名文件和口令须独立备份，丢失后将无法用相同证书覆盖安装。

使用 Android Studio 的签名工具，或在构建成功后使用 PowerShell 7.2 及以上版本运行仓库脚本。下例从仓库外读取密钥路径，口令由 apksigner 交互提示。

```powershell
.\scripts\sign-release.ps1 -KeyStore $env:FREEZE_KEYSTORE -Alias ramreturn
```

原构建使用已有的 PKCS#12 文件和独立口令文件。需要沿用时传入 `-PasswordFile` 指向仓库外的口令文件。脚本只使用现有密钥，签名后会验证 APK 并输出证书摘要及文件 SHA-256。核对证书后再发布，避免把调试包、签名材料或用户数据放进发布附件。
