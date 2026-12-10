import SwiftUI
import UIKit

@main
struct ToDeskGuideDemoApp: App {
    var body: some Scene {
        WindowGroup { GuideView() }
    }
}

// MARK: - [FEATURE] 第三方 App 通过 URL Scheme 接入 ToDesk
@MainActor
private struct GuideView: View {
    private enum Action: String { case bind = "绑定", pip = "小窗", fullscreen = "全屏" }
    private let callbackTimeout: TimeInterval = 210
    @Environment(\.scenePhase) private var scenePhase
    @State private var confirmRebind = false
    @State private var rebindState = ""
    private let callback = URL(string: "tdguidedemo://todesk/result")!

    @AppStorage("deviceID") private var deviceID = ""
    // 跳转到 ToDesk 期间 Demo 可能被系统回收，回调冷启动时仍需核对原请求。
    @AppStorage("pendingState") private var pendingState = ""
    @AppStorage("pendingAction") private var pendingAction = ""
    @AppStorage("pendingStartedAt") private var pendingStartedAt = 0.0
    @AppStorage("requestURL") private var requestURL = ""
    @AppStorage("callbackURL") private var callbackURL = ""
    @AppStorage("result") private var result = "等待操作"

    var body: some View {
        Form {
            Section {
                HStack(spacing: 12) {
                    Button("绑定") { open(.bind) }
                    Button("小窗") { open(.pip) }.disabled(deviceID.isEmpty)
                    Button("全屏") { open(.fullscreen) }.disabled(deviceID.isEmpty)
                }
                .buttonStyle(.borderedProminent)
            } footer: {
                if deviceID.isEmpty { Text("请先绑定一台电脑。") }
            }
            Section("结果") { Text(verbatim: result) }
            Section("请求 URL") {
                Text(verbatim: requestURL.isEmpty ? "尚未发送" : requestURL)
            }
            Section("回调 URL") {
                Text(verbatim: callbackURL.isEmpty ? "尚未收到" : callbackURL)
            }
        }
        .textSelection(.enabled)
        .onOpenURL(perform: receive)
        .onAppear { expirePending() }
        .onChange(of: scenePhase) { phase in
            if phase == .active { expirePending() }
        }
        .task(id: pendingState) {
            expirePending()
            let expected = pendingState
            guard !expected.isEmpty else { return }
            let remaining = max(0, callbackTimeout - (Date().timeIntervalSince1970 - pendingStartedAt))
            do {
                try await Task.sleep(nanoseconds: UInt64(remaining * 1_000_000_000))
            } catch { return }
            guard pendingState == expected else { return }
            expirePending()
        }
        .alert("重新绑定？", isPresented: $confirmRebind) {
            Button("继续等待", role: .cancel) {}
            Button("重新绑定") {
                // 确认期间可能已收到回调，只允许清理当时的旧请求。
                guard pendingState.isEmpty || pendingState == rebindState else { return }
                clearPending()
                open(.bind)
            }
        } message: {
            Text("结束本地等待并重新绑定，已有绑定会保留。这不会取消 ToDesk 中仍在进行的操作，旧请求的迟到结果将被忽略。")
        }
    }

    // MARK: - [FEATURE] 发起绑定或远控
    /// 绑定和小窗携带本次请求的 state，全屏连接的结果由 ToDesk 展示。
    private func open(_ action: Action) {
        expirePending()
        if !pendingState.isEmpty {
            if action == .bind {
                rebindState = pendingState
                confirmRebind = true
            } else {
                result = "仍在等待上一次回调。如请求已中断，可点击“绑定”重新发起。"
            }
            return
        }
        guard action == .bind || !deviceID.isEmpty else { return }
        var components = URLComponents()
        components.scheme = "todesk"
        components.host = "external"
        components.path = action == .bind ? "/bind" : "/connect"
        var items: [URLQueryItem] = []
        if action != .bind {
            items.append(URLQueryItem(name: "anonymous_device_id", value: deviceID))
            items.append(URLQueryItem(name: "mode", value: action == .pip ? "pip" : "fullscreen"))
        }
        let state = action == .fullscreen ? "" : UUID().uuidString
        if !state.isEmpty {
            items.append(URLQueryItem(name: "callback", value: callback.absoluteString))
            items.append(URLQueryItem(name: "state", value: state))
        }
        components.queryItems = items
        guard let url = components.url else { return }

        pendingAction = state.isEmpty ? "" : action.rawValue
        pendingStartedAt = state.isEmpty ? 0 : Date().timeIntervalSince1970
        pendingState = state
        requestURL = url.absoluteString
        callbackURL = ""
        result = action == .fullscreen ? "正在打开 ToDesk" : "\(action.rawValue) · 等待回调"
        UIApplication.shared.open(url, options: [:]) { opened in
            guard requestURL == url.absoluteString else { return }
            if action != .fullscreen && pendingState != state { return }
            if !opened {
                clearPending()
                result = "系统未能打开 ToDesk"
            } else if action == .fullscreen {
                result = "已打开 ToDesk，请在 ToDesk 中查看连接状态。"
            }
        }
    }

    // MARK: - [FEATURE] 展示回调并保存绑定结果
    /// 两种操作共用回调地址，通过 state 匹配请求，仅在绑定成功时更新设备标识。
    private func receive(_ url: URL) {
        guard let components = URLComponents(url: url, resolvingAgainstBaseURL: false),
              components.scheme == callback.scheme, components.host == callback.host,
              components.path == callback.path else { return }
        expirePending()
        callbackURL = url.absoluteString
        let items = components.queryItems ?? []
        let keys = ["code", "state", "anonymous_device_id"]
        guard !keys.contains(where: { key in
            items.filter { $0.name == key }.count > 1
        }) else { return }
        // 旧回调只记录地址，不覆盖新请求的结果或等待状态。
        guard !pendingState.isEmpty,
              items.first(where: { $0.name == "state" })?.value == pendingState,
              let code = items.first(where: { $0.name == "code" })?.value,
              !code.isEmpty else { return }
        let isBinding = pendingAction == Action.bind.rawValue
        let id = items.first(where: { $0.name == "anonymous_device_id" })?.value
        if isBinding && code == "ok" && (id?.isEmpty ?? true) { return }
        let action = pendingAction
        clearPending()
        result = "\(action) · code=\(code)"
        if isBinding && code == "ok", let id = id {
            deviceID = id
        }
    }

    // MARK: - [FIX] 请求等待跨冷启动保存，过期后释放本地状态
    private func clearPending() {
        pendingState = ""
        pendingAction = ""
        pendingStartedAt = 0
    }

    private func expirePending() {
        guard !pendingState.isEmpty else { return }
        let age = Date().timeIntervalSince1970 - pendingStartedAt
        // 旧版本没有时间和类型记录，不能继续接受其迟到结果。
        if pendingStartedAt <= 0 || age < 0 || age >= callbackTimeout ||
            (pendingAction != Action.bind.rawValue && pendingAction != Action.pip.rawValue) {
            clearPending()
            result = "上次请求已超时或中断，已结束本地等待，可以重新发起。原设备绑定保留。"
        }
    }
}
