# ToDesk Android 接入示例

独立 Android 工程，演示绑定电脑、全屏远控、小窗远控和回调处理。完整协议见 [接入指南](../../README.md)。

## 构建

需要 JDK 17、Android SDK 35。工程使用 Gradle 8.7 Wrapper 和 Android Gradle Plugin 8.6.1，最低 Android API 23。

设置 `ANDROID_HOME`，或在工程目录创建不入库的 `local.properties`，配置 `sdk.dir`。在本目录执行：

```bash
./gradlew :app:assembleDebug
```

输出为 `app/build/outputs/apk/debug/app-debug.apk`，使用本机默认调试签名。首次构建需要联网下载 Gradle 和构建依赖。

## 使用

1. 安装 ToDesk Android 5.5.0 或以上版本，准备被控电脑。
2. 安装 Demo，点击绑定，在 ToDesk 中选择电脑并返回。
3. 点击“小窗”或“全屏”发起远控。在“结果”“请求 URL”“回调 URL”中查看最近一次操作，长按文本可复制。

全屏不接收回调；示例的小窗请求携带 callback。无回调的小窗调用方式见接入指南。

示例包名为 `dev.local.todeskexternaldemo`，回调 Scheme 为 `todeskdemolocal`，host 为 `bindresult` 或 `controlresult`。集成到自己的应用时请替换为自己的包名和回调地址，并同步修改 Manifest。

示例默认省略可选参数 `callback_package`。需要限定回调目标时，在请求中追加自己的包名。

## 结果与本地存储

绑定和小窗使用持久化的 state 匹配回调，在 Activity 的 onCreate/onNewIntent 处理结果。超过 210 秒自动结束本地等待。等待期间点击“绑定”可确认重新发起绑定。

设备标识、结果以及最近的请求和回调 URL 保存在 App 私有存储，系统备份已禁用。URL 可能包含设备标识，分享前请脱敏。

自定义 Scheme 和 state 不构成调用方身份认证。应用安装检测只证明 URI 可以被处理，不保证客户端已支持本协议。
