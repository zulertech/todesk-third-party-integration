# 第三方应用接入ToDesk

让你的 App 一键打开 ToDesk，帮助用户选择电脑并发起全屏或小窗远控。提供 [Android](example/android/README.md)、[iOS](example/ios) 接入示例，以及完整参数和结果码说明，无需集成远控 SDK。

## 能做什么

用户在你的 App 中点击“连接电脑”，即可打开 ToDesk。登录、选择电脑、连接验证和远程操作均由 ToDesk 完成。

### 常见使用场景

如果你的 App 已有设备、工作台或工单入口，可以把 ToDesk 作为远控能力接入。下图为场景示意，实际页面以你的 App 和 ToDesk 为准。

| 移动办公 | IT 运维 | 远程协助 |
| --- | --- | --- |
| ![移动办公场景示意](pic/01-移动办公.png) | ![IT 运维场景示意](pic/02-IT运维.png) | ![远程协助场景示意](pic/03-远程协助.png) |
| 从“我的设备”或办公门户连接自己的电脑，处理文件和内部系统。 | 从设备列表或运维控制台发起远控，排查故障、处理配置问题。 | 从工单、会话或设备卡片打开已授权电脑，减少手动输入设备标识。 |

以上场景均不绕过 ToDesk 的账号、密码和访问权限验证；具体可选设备以 ToDesk 页面展示为准。

接入分为两步：

**1. 关联电脑**

用户在 ToDesk 中选择当前账号下可关联的电脑，ToDesk 将设备标识返回你的 App，供后续连接使用。

![关联电脑：选择设备并确认关联](pic/功能宣传配图一.png)

**2. 发起远控**

你的 App 使用保存的设备标识打开 ToDesk，支持全屏远控和画中画小窗两种模式。

![发起远控：支持全屏远控和小窗远控](pic/功能宣传配图二.png)

关联电脑只是记住连接目标，不代表获得免密访问权限；连接时仍需通过 ToDesk 的验证。

## 支持范围

| 项目 | 支持范围 |
| --- | --- |
| 发起调用的 App | Android、iOS |
| 远程电脑 | Windows、macOS、Linux，以 ToDesk 设备选择页面实际展示为准 |
| ToDesk 最低版本 | Android、iOS 均为 5.5.0 |
| Android 小窗 | Android 11 及以上，且系统支持画中画并已授予相应权限 |
| iOS 小窗 | iOS 15.0 及以上 |

**调用协议：** `todesk://`（绑定使用 `/external/bind`，连接使用 `/external/connect`）。

## 阅读导航

- [使用流程](#1-使用流程)
- [接口与参数](#2-接口与参数)
- [调用示例](#3-调用示例)
  - [Android](#31-android)
  - [iOS](#32-ios)
- [回调结果](#4-回调结果)
- [结果码](#5-结果码)
- [接入细节](#6-接入细节)
- [超时与异常恢复](#7-超时与异常恢复)
- [协议速查](#8-协议速查)
- [Android 示例工程](#android-示例工程)
- [iOS 示例工程](#ios-示例工程)
- [安全与合规提示](#安全与合规提示)
- [许可证](#许可证)

## 1. 使用流程

1. 第三方应用发起绑定，用户在 ToDesk 登录并选择电脑。
2. ToDesk 回调第三方，返回 `anonymous_device_id`，第三方保存该字符串。
3. 第三方使用保存的标识发起全屏或小窗远控。

## 2. 接口与参数

绑定：`todesk://external/bind`

连接：`todesk://external/connect`

| 参数 | 绑定 | 连接 | 说明 |
| --- | --- | --- | --- |
| `anonymous_device_id` | 不传 | 必填 | 绑定返回的设备标识；原样保存、原样传入 |
| `mode` | 不传 | 可选 | 远控模式：`fullscreen`（默认）或 `pip` |
| `callback` | 必填 | 可选 | 第三方回调地址；填写方式见下文 |
| `callback_package` | 可选 | 可选 | Android 选填，指定回调包名 |
| `state` | 可选 | 可选 | 请求标识，回调原样返回，最长 256 字符；建议每次生成新的 UUID |

`callback` 填写第三方 App 已注册、用于接收结果的自定义回调地址，例如：

```text
partnerdemo://todesk/result
```

- 将 `partnerdemo` 替换为自己 App 专用的 Scheme，并在应用中注册对应的回调入口；建议使用小写英文字母开头、由小写字母和数字组成的名称。
- 保留 `scheme://host/path` 的结构，其中 host 必填，path 按自己的回调入口配置；示例中 host 是 `todesk`，path 是 `/result`。
- 使用应用回调地址，而非网页链接或系统协议地址；地址保持在 2048 字符以内，不带用户名、密码或 `#` 片段。
- 如需附带业务参数，可以追加查询参数；`code`、`state`、`anonymous_device_id` 留给 ToDesk 写入结果，不在 callback 地址中预填。

使用下方示例中的 URI 构造器编码参数。Android 的 `callback_package` 需与 `callback` 一同传入；iOS 不支持此参数，无需填写。

### 回调规则

| 请求 | 是否必须传回调 | 是否回跳第三方 |
| --- | --- | --- |
| 绑定 | 是 | 成功、取消或失败时回调 |
| 全屏连接 | 否 | 不回跳，包括连接失败；即使传了回调也不会使用 |
| 小窗连接 | 否 | 传了回调才回跳；省略时结果在 ToDesk 内处理 |

ToDesk 通过打开 `callback` 地址返回第三方 App，并在地址中附带本次请求的结果。

## 3. 调用示例

以下双端示例使用 `state` 匹配回调。需要回调时，调用前保存请求类型、`state` 和开始时间，收到结果后结束对应请求的等待；具体存储方式由接入方决定。

### 3.1 Android

ToDesk Android 包名为 `youqu.android.todesk`。在 Manifest 中声明 ToDesk 查询及回调入口；示例中的回调 Activity 和 `partnerdemo` Scheme 需替换为自己的值，ToDesk 包名保持不变：

```xml
<queries>
    <package android:name="youqu.android.todesk" />
</queries>
<!-- 放在 application 内 -->
<activity
    android:name=".ToDeskCallbackActivity"
    android:exported="true"
    android:launchMode="singleTop">
    <intent-filter>
        <action android:name="android.intent.action.VIEW" />
        <category android:name="android.intent.category.DEFAULT" />
        <category android:name="android.intent.category.BROWSABLE" />
        <data android:scheme="partnerdemo" android:host="todesk" android:path="/result" />
    </intent-filter>
</activity>
```

先检测 Android 调用入口（需要前述 `<queries>`）：

```kotlin
fun canOpenToDesk(context: Context): Boolean =
    Intent(Intent.ACTION_VIEW, Uri.parse("todesk://external/bind")).apply {
        setPackage("youqu.android.todesk")
        addCategory(Intent.CATEGORY_BROWSABLE)
    }.resolveActivity(context.packageManager) != null
```

此检测仅确认能否打开 ToDesk，不代表支持本接口。

以下 Kotlin 从 Activity 发起绑定：

```kotlin
val state = java.util.UUID.randomUUID().toString()
val bindUri = Uri.Builder()
    .scheme("todesk").authority("external").path("/bind")
    .appendQueryParameter("callback", "partnerdemo://todesk/result")
    .appendQueryParameter("state", state)
    .build()

try {
    startActivity(Intent(Intent.ACTION_VIEW, bindUri).apply {
        setPackage("youqu.android.todesk")
        addCategory(Intent.CATEGORY_BROWSABLE)
    })
} catch (e: ActivityNotFoundException) {
    // 提示安装支持本协议的 ToDesk。
} catch (e: SecurityException) {
    // 提示系统未允许打开 ToDesk。
}
```

全屏连接：

```kotlin
val connectUri = Uri.Builder()
    .scheme("todesk").authority("external").path("/connect")
    .appendQueryParameter("anonymous_device_id", savedAnonymousDeviceId)
    .appendQueryParameter("mode", "fullscreen")
    .build()
// 使用上面的 ACTION_VIEW / setPackage 方式启动。
```

示例从 Activity 发起调用；如果使用 Application 或 Service 的 Context，请添加 `FLAG_ACTIVITY_NEW_TASK`。

#### 小窗连接

```kotlin
// savedAnonymousDeviceId 为绑定成功后持久化保存的原始值。
val state = java.util.UUID.randomUUID().toString()
val pipUri = Uri.Builder()
    .scheme("todesk").authority("external").path("/connect")
    .appendQueryParameter("anonymous_device_id", savedAnonymousDeviceId)
    .appendQueryParameter("mode", "pip")
    .appendQueryParameter("callback", "partnerdemo://todesk/result")
    .appendQueryParameter("state", state)
    .build()
// 保存本次请求，再按前述方式 startActivity。
// 不需要回调时，省略 callback 和 callback_package 两项，不建立回调等待。
```

#### 接收回调

在回调 Activity 的 `onCreate` 和 `onNewIntent` 中处理回调。以下示例使用 `state` 匹配请求：

```kotlin
private fun handleToDeskCallback(intent: Intent) {
    val uri = intent.data ?: return
    if (uri.scheme != "partnerdemo" || uri.host != "todesk" ||
        uri.path != "/result" || !uri.isHierarchical) return
    val keys = listOf("code", "state", "anonymous_device_id")
    if (keys.any { uri.getQueryParameters(it).size > 1 }) return
    val state = uri.getQueryParameter("state") ?: return
    val code = uri.getQueryParameter("code") ?: return
    if (state.isBlank() || code.isBlank()) return
    // 用 state 查找已保存的请求，忽略不匹配、重复或过期的结果。
    // 只有绑定成功且 anonymous_device_id 非空时，才保存设备标识。
    // 其他结果保留原有绑定；结束对应请求的等待并更新界面。
    intent.data = null
}
```

以上为代码片段，完整实现见 [Android 示例工程](example/android)。

### 3.2 iOS

在第三方 App 的 `Info.plist` 中注册回调 Scheme。以下使用 `partnerdemo://todesk/result`，接入时替换为应用专用的 Scheme。

```xml
<key>CFBundleURLTypes</key>
<array>
    <dict>
        <key>CFBundleURLSchemes</key>
        <array>
            <string>partnerdemo</string>
        </array>
    </dict>
</array>
```

如需使用 `canOpenURL` 检测调用入口，还需配置查询白名单：

```xml
<key>LSApplicationQueriesSchemes</key>
<array>
    <string>todesk</string>
</array>
```

```swift
import UIKit

let canOpenToDesk = UIApplication.shared.canOpenURL(
    URL(string: "todesk://external/bind")!
)
```

此检测仅确认能否打开 ToDesk，不代表支持本接口。`open` 的完成回调仅表示是否打开 ToDesk，业务结果由 `callback` 返回。

在按钮点击时发起绑定，使用 `URLComponents` 编码参数：

```swift
let state = UUID().uuidString
var request = URLComponents(string: "todesk://external/bind")!
request.queryItems = [
    URLQueryItem(name: "callback", value: "partnerdemo://todesk/result"),
    URLQueryItem(name: "state", value: state)
]
if let url = request.url {
    // 保存本次请求，再打开 ToDesk。
    UIApplication.shared.open(url, options: [:]) { opened in
        if !opened {
            // 结束本次 state 对应的等待，提示未能打开 ToDesk，并允许重试。
        }
    }
}
```

全屏连接：

```swift
var request = URLComponents(string: "todesk://external/connect")!
request.queryItems = [
    URLQueryItem(name: "anonymous_device_id", value: savedAnonymousDeviceId),
    URLQueryItem(name: "mode", value: "fullscreen")
]
// 按上面的 UIApplication.shared.open 方式启动。
```

#### 小窗连接

```swift
let state = UUID().uuidString
var request = URLComponents(string: "todesk://external/connect")!
request.queryItems = [
    URLQueryItem(name: "anonymous_device_id", value: savedAnonymousDeviceId),
    URLQueryItem(name: "mode", value: "pip"),
    URLQueryItem(name: "callback", value: "partnerdemo://todesk/result"),
    URLQueryItem(name: "state", value: state)
]
// 保存本次请求，再按前述方式打开 ToDesk。
// 不需要回调时省略 callback，不建立回调等待。
```

#### 接收回调

在 SwiftUI 的 `.onOpenURL` 或 UIKit 的 URL 接收入口处理回调，兼顾 App 未运行和已运行两种情况：

```swift
func handleToDeskCallback(_ url: URL) {
    guard let parts = URLComponents(url: url, resolvingAgainstBaseURL: false),
          parts.scheme == "partnerdemo", parts.host == "todesk",
          parts.path == "/result" else { return }
    let items = parts.queryItems ?? []
    let keys = ["code", "state", "anonymous_device_id"]
    guard !keys.contains(where: { key in
        items.filter { $0.name == key }.count > 1
    }) else { return }
    guard let state = items.first(where: { $0.name == "state" })?.value,
          let code = items.first(where: { $0.name == "code" })?.value,
          !state.isEmpty, !code.isEmpty else { return }
    // 用 state 查找已保存的请求，忽略不匹配、重复或过期的结果。
    // 只有绑定成功且 anonymous_device_id 非空时，才保存设备标识。
    // 其他结果保留原有绑定；结束对应请求的等待并更新界面。
}
```

以上为代码片段，完整实现见 [iOS 示例工程](example/ios)。示例工程使用自己的回调地址，接入时请替换为你的 App 已注册的地址。

## 4. 回调结果

绑定成功示意（`<...>` 为占位符）：

```text
partnerdemo://todesk/result?code=ok&state=<请求标识>&anonymous_device_id=<设备标识>
```

| 返回字段 | 说明 |
| --- | --- |
| `code` | 本次请求的结果，见下方结果码表 |
| `state` | 原样返回请求中的值；未传时为空字符串 |
| `anonymous_device_id` | 仅绑定成功时返回，后续连接时原样传入 |

回调地址原有的业务参数会保留。小窗连接成功表示远控画面已就绪并已进入小窗；之后断线、关闭小窗或结束远控不会再次回调。

## 5. 结果码

`code` 为字符串，`ok` 表示成功。请将其他结果码转换为用户可理解的提示，未知值按通用失败处理并结束等待。

“适用平台”表示当前客户端会返回该结果码的平台。

| code | 适用平台 | 含义 | 建议处理 |
| --- | --- | --- | --- |
| `ok` | Android / iOS | 绑定成功，或小窗远控成功 | 保存绑定标识或结束本次等待 |
| `cancelled` | Android / iOS | 用户取消登录、设备选择、授权等待或密码输入 | 结束等待，不自动重试 |
| `busy` | Android / iOS | 已有请求、远控或其他连接操作占用 | 等待用户完成当前操作后重试 |
| `offline` | Android / iOS | 目标设备离线 | 设备上线后重试 |
| `timeout` | Android / iOS | 请求或授权等待超时 | 用户确认后重试 |
| `auth_failed`、`not_allowed` | Android：`not_allowed`；iOS：两者 | 授权或访问权限未通过 | 检查被控端授权及访问设置后重试 |
| `connect_failed` | Android / iOS | 其他连接失败 | 查看 ToDesk 内提示 |
| `disconnected` | Android / iOS | 请求完成前连接断开 | 检查网络和被控端后重试 |
| `device_unavailable` | Android / iOS | 所选设备或设备标识当前不可用 | 确认绑定时使用的 ToDesk 账号，必要时重新绑定 |
| `invalid_request` | Android / iOS | 参数不合法；iOS 也可能表示设备标识无法用于当前账号 | 检查参数；iOS 同时确认账号，必要时重新绑定 |
| `pip_unsupported` | Android / iOS | 系统或客户端未支持小窗 | 使用全屏模式 |
| `pip_permission_required` | Android | 未获得系统画中画权限 | 用户在系统设置授予权限后重试 |
| `pip_unavailable`、`pip_failed` | Android：两者；iOS：`pip_failed` | 本次未能进入小窗 | 稍后重试或使用全屏 |
| `feature_disabled` | Android / iOS | 接入能力未开放 | 提示当前不可用，不循环重试 |
| `superseded` | Android | 绑定请求被新的绑定请求替换 | 仅结束对应 `state` 的旧请求，保留新请求；不主动跳转页面、不自动重试 |
| `account_changed` | Android | 请求期间账号不再与已确认账号一致 | 确认账号后重新发起 |
| `session_changed` | Android / iOS | 完成前远控会话已变化 | 确认当前远控后重试 |
| `pip_exit_failed`、`pip_exit_timeout` | Android | 未能退出当前小窗以继续绑定 | 返回 ToDesk 处理当前小窗后重试 |
| `unavailable`、`interrupted` | Android：两者；iOS：`unavailable` | 本次请求未能完成 | 结束等待，由用户重新发起 |


### 双端结果差异

以下场景的双端结果有所不同：

| 场景 | Android | iOS |
| --- | --- | --- |
| 免密授权等待超时 | `timeout` | `auth_failed` |
| 无已有远控占用时，设备标识无法用于当前账号 | `device_unavailable` | `invalid_request` |
| 上一次绑定尚未完成，再次发起有效绑定 | 旧请求返回 `superseded`，继续新请求 | 新请求返回 `busy`，继续旧请求 |

## 6. 接入细节

### 设备与连接权限

可关联 Windows、macOS、Linux 电脑，具体可选设备以 ToDesk 页面展示为准。请由用户主动触发绑定。

绑定仅用于保存连接目标，不代表免密授权。登录、密码验证和访问权限由 ToDesk 处理；接口不接收或返回远控密码。

### 小窗要求

Android 小窗远控要求 Android 11 / API 30 或以上，且系统支持画中画、已授予 ToDesk 相应权限。无法使用时，可提示用户授权或改用全屏模式。

iOS 小窗要求 iOS 15.0 或以上。

### 保存设备标识

保存绑定返回的 `anonymous_device_id`，后续连接时原样传入，无需定期刷新。连接时需使用绑定时的 ToDesk 账号；标识不可用时，可引导用户确认账号或重新绑定。

### 已有远控与并发请求

绑定不会主动断开已有远控。请求连接时，ToDesk 可能复用同一设备的连接；已有其他连接或请求占用时，可能返回 `busy`。请避免并发发起请求，不要自动循环重试。

## 7. 超时与异常恢复

Android 和 iOS 请求处理阶段的超时上限为 180 秒，包含该阶段的登录、用户选择和连接等等待；启动准备和回调投递可能带来额外耗时。回调可能延迟，也可能因进程被回收、系统拦截或地址配置错误而无法送达。需要回调的请求应设置本地等待超时，并允许用户结束等待或重试。

结束本地等待不会取消 ToDesk 内的请求或已建立的远控。重试时生成新的 `state`，忽略迟到或重复的旧回调。

## 8. 协议速查

下列 `<...>` 为占位符，发送时须替换并 URL 编码。

```text
绑定请求：
todesk://external/bind?callback=<callback>&state=<state>

绑定成功：
<callback>?code=ok&state=<state>&anonymous_device_id=<id>

绑定失败：
<callback>?code=<失败码>&state=<state>

全屏请求：
todesk://external/connect?anonymous_device_id=<id>&mode=fullscreen
→ 成功、失败、取消、超时均不回调

小窗请求（需要回调）：
todesk://external/connect?anonymous_device_id=<id>&mode=pip&callback=<callback>&state=<state>
→ 成功：<callback>?code=ok&state=<state>
→ 失败：<callback>?code=<失败码>&state=<state>

小窗请求（不需要回调）：
todesk://external/connect?anonymous_device_id=<id>&mode=pip
→ 不回调
```

以上回调示意使用不带查询参数的地址；若地址已有参数，结果会追加在其后。

## Android 示例工程

参见 [example/android](example/android/README.md)。示例包含设备绑定、全屏连接、小窗连接及请求与回调记录。

## iOS 示例工程

使用 Xcode 打开 [ToDeskGuideDemo.xcodeproj](example/ios/ToDeskGuideDemo.xcodeproj)，部署目标为 iOS 15.0。真机运行时请配置自己的签名。

## 安全与合规提示

本协议及示例仅用于帮助合法应用接入 ToDesk 官方开放能力。接入方应遵守适用法律法规、ToDesk 用户协议、隐私政策及开放能力使用规则，并满足以下要求：

- 仅在自有应用或已获得合法授权的业务场景中接入，不得用于未经授权的远程控制、设备访问、数据采集、监控、骚扰、欺诈、赌博、刷单、绕过实名认证或其他违法违规活动。
- 由用户主动触发绑定和连接。接入方应自行完成其 App 所需的用户告知与授权，说明自身处理调用结果、回调参数及 `anonymous_device_id` 的目的和范围；ToDesk 不替代接入方履行隐私告知义务。可关联、可连接的设备范围由 ToDesk 根据账号权限和设备状态提供，以 ToDesk 页面展示及连接验证结果为准，不得宣称可访问任意设备或账号下的全部设备。不得在用户不知情的情况下静默发起请求、保存设备标识或收集 ToDesk 密码、验证码等敏感信息。
- 不尝试破解、逆向、篡改或绕过 ToDesk 的登录验证、设备授权、风控、加密、审计及小窗 / 全屏限制，不将 `anonymous_device_id` 当作免密凭证或访问令牌。
- 妥善保管回调地址、`state`、设备标识及业务数据，采取必要的访问控制、传输加密和日志脱敏措施；发现异常调用、信息泄露或滥用风险时，及时停止相关功能并配合调查处理。

### 终端用户防骗提醒

- 仅向已确认身份和服务用途的人员开放远程协助，不要因“客服退款”“注销账号”“涉嫌案件”“屏幕共享核验”等说辞向陌生人发起远控或共享屏幕。
- 正规客服、公检法机关或 ToDesk 工作人员不会通过远程控制要求你转账、购买虚拟货币，或索取短信验证码、支付密码、人脸识别信息。
- 连接前核对设备名称和操作内容；远控过程中如出现转账、下载陌生软件、修改密码、关闭安全软件等非预期操作，应立即结束连接并退出 ToDesk。
- 设备绑定只代表记住连接目标，不代表免除登录、密码、设备授权或风控验证；请勿将账号、密码、验证码或绑定链接透露给他人。

第三方应用由其开发者独立运营，并自行承担应用内容、隐私说明、用户授权、数据处理、回调服务及业务行为对应的责任。若接入方违反法律法规、本提示或 ToDesk 相关规则，ToDesk 可依法限制或终止相关开放能力，并保留追究责任的权利。

## 许可证

本仓库中的文档、示例代码及其他自有内容采用 MIT 许可证，详见 [LICENSE](LICENSE)。ToDesk 客户端及相关服务不包含在本仓库内，其使用受 ToDesk 用户协议和隐私政策约束。`example/android` 中的 Gradle Wrapper 属于第三方组件，仍适用 Apache License 2.0；完整许可证见 [licenses/Apache-2.0.txt](licenses/Apache-2.0.txt)，第三方声明见 [NOTICE](NOTICE)。
