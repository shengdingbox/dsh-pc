# Whaleness Desktop（Kotlin / Compose Desktop）

基于仓库现有 **KMP `shared` 模块** 实现的 Windows 桌面客户端，使用 Kotlin + Compose Multiplatform（JVM Desktop）。与 `androidApp`、`DeepSeekHarnessMobile` 共享同一套协议、握手与业务投影逻辑。

> 之前新增的 `windowsApp/`（Electron 版本）保持原样未改动；本项目与其相互独立。

## 运行

要求：JDK 17（`JAVA_HOME` 指向 JDK 17）、Windows 10/11。Gradle Wrapper 为仓库自带的 9.3.1。

```bat
cd dsh-mobile-1
gradlew.bat :desktopApp:run
```

或在 Git Bash 中：

```bash
JAVA_HOME=/c/Users/<you>/.jdks/ms-17.0.16 ./gradlew :desktopApp:run
```

首次启动进入配对引导页：在桌面端 DeepSeek Harness 的 WebUI 中打开移动端配对，复制配对内容（Base64URL 文本），粘贴后点击「配对并连接」。

可选打包命令（本轮未构建安装包，需本机具备 JDK `jpackage` / WiX 等工具链）：

```bat
gradlew.bat :desktopApp:createDistributable
gradlew.bat :desktopApp:packageMsi
```

## KMP 共享代码的使用方式

`desktopApp` 通过 `implementation(project(":shared"))` 依赖 KMP 模块的 JVM variant，桌面端只保留平台 I/O 与 Compose UI：

| 能力 | 使用的共享 KMP 代码 |
| --- | --- |
| WebSocket 连接、鉴权、重连、心跳、请求 lane/超时、附件缓存、配对/身份校验 | `gateway.GatewayRuntime`、`gateway.SplitGatewayTransport`、`gateway.GatewayRequests`、`gateway.GatewayPairingPayloadParser`、`gateway.GatewayIdentity`、`platform.Gateway*` 接口 |
| 帧编解码与全部 DTO | `protocol.GatewayWireDecoder`、`protocol.GatewayFrame`、`gateway.*`、`protocol.*` |
| 会话列表、分组、归档、标题/运行态合并 | `domain.SessionListReducer` / `SessionListState` / `SessionSummary` |
| 对话事件投影（流式文本/思考、工具调用/结果、状态行、文件卡片） | `projection.ConversationProjector`、`ConversationItem`、`ConversationProjectionLabels` |
| Human Question 与工具审批状态机 | `facade.SharedQuestionStore`、`facade.SharedApprovalStore`（及 `SharedQuestionSnapshot` / `SharedApprovalSnapshot`） |
| 原始历史事件归一化 | `protocol.RawSessionEvent.normalized(sessionId)` |

桌面端自己实现的仅有平台适配：`DesktopGatewayTransport`（OkHttp WebSocket）、`DesktopGatewayPreferences` / `DesktopGatewayCredentialStore`（主机档案 + Windows DPAPI 加密）、`DesktopAttachmentCache`（磁盘缓存）、`DesktopNetworkMonitor`、`DesktopClock`、系统托盘通知，以及 Compose 界面。

对仓库其它位置的改动（均为新增桌面目标所必需，未改动 `windowsApp/`）：

- `shared/build.gradle.kts`：增加 `jvm()` 目标、`kspJvm`、`jvmToolchain(17)`；`shared/src/jvmMain/.../JvmChatCacheLog.kt` 提供 `writeChatCacheLog` 的 JVM actual（Room 构造器 actual 由 Room KSP 生成）。已用 `:shared:compileAndroidMain` 验证 Android 目标仍可编译。
- `settings.gradle.kts`：`include(":desktopApp")`。
- `build.gradle.kts` / `gradle/libs.versions.toml`：声明 `kotlin-jvm` 与 `compose-multiplatform`（1.13.0）插件。`desktopApp/build.gradle.kts` 额外引入 PDFBox 2.0.31 与 JavaFX 21.0.5（Windows 原生模块）用于 PDF/音视频/HTML 预览。

## 已实现功能

- **配对与多主机**：version 2 配对内容校验、一次性配对码换长期 token、多主机档案（别名、首选连接地址、断开/重连）、自动连接上次主机；设备 token 与 device id 使用 Windows DPAPI 加密保存（非 Windows 回退 Base64 并显式标记）。
- **连接**：`dsh-mobile-v1`、控制/会话双通道、旧网关单连接兼容、自动重连与候选地址策略均由共享 `GatewayRuntime` / `SplitGatewayTransport` 驱动。
- **会话**：工作区/会话列表、分组、本地搜索、新建会话（选择工作区）、重命名、归档、运行中状态、等待提问/审批标记、最近会话；与 Android/iOS 一致，历史/侧栏列表使用共享 `SessionSummary.isVisibleInHistory` 过滤，**隐藏空白会话（发出首条消息前）与子代理会话（`origin == "subagent"`）**。
- **对话**：历史分页加载（`beforeSeq` 向上加载）、实时流式事件、Markdown 渲染（标题/段落/行内代码/代码块带语言、语法高亮与复制按钮/表格支持全屏预览、复制与导出 CSV/列表/任务列表/引用/分隔线/链接）、思考过程折叠块、工具调用与工具结果卡片、状态行、图片附件按需拉取与灯箱预览、文件卡片。
- **文字复制**：对话消息与 Markdown 内容可拖选复制（`SelectionContainer`）；用户与助手消息底部提供「复制」文字按钮，消息区域支持右键菜单「复制文字 / 引用回复」。
- **回合耗时**：接入共享 `SharedTurnTimingStore`，在 `turn/start` 与历史边界建立计时，运行中在输入区实时显示已用时间。
- **交互式 Agent 流程**：Human Question 单选/多选/自定义回答与取消；工具审批「允许一次 / 拒绝」；优先展示中文 `displayReason`。
- **会话管理增强**：会话置顶/取消置顶（侧栏置顶优先排序）、服务端全文搜索（`search` 请求，结果合并本地标题/ID 匹配并在侧栏展示命中片段）、排队消息管理（`SharedQueueStore` 驱动的 queued 项展示、编辑回填输入框、移除、立即插话）。
- **消息与轨迹**：回复引用（`message-quotes-v1`，在消息上点击引用会把 `> 原文` 插入输入框并以 `textParts` 发送）；「轨迹」弹窗复用共享 `TrajectoryProjection` 展示 User/Context/Request/Assistant/Tool 节点、模型与 Token 用量、耗时与事件摘要；GenUI 交互块以卡片兼容渲染（优先 `fallbackMarkdown`，否则展示格式化 JSON 预览，不再显示原始围栏）。
- **斜杠命令**：输入 `/` 触发命令面板（`SharedSlashCommandStore`，`commands` / `command-execute` 能力），支持 `immediate`、`input`、`select` 三类命令的筛选、执行、选项选择与结果展示。
- **Agent 预设切换**：会话信息抽屉内读取并切换智能体预设（`SharedSessionAgentPresetStore`，`agent-presets` / `session-agent-preset` / `select-agent-preset`），切换后自动刷新命令目录，锁定状态禁用切换。
- **工作区改动评审**：会话头部展示改动文件数入口（`SharedWorkspaceChangesStore`，`workspace-changes-v1`），监听 `workspace/changes` 事件，弹窗查看文件摘要、逐文件 diff 行（新增/删除/上下文着色）与关闭返回。
- **文件上传**：输入框回形针按钮选择任意文件（`SharedFileUploadStore`，`file-upload-v1`，最多 20 个、单个不超过 512 MiB），桌面端在 `%APPDATA%\WhalenessDesktop\upload-drafts\` 复制草稿并计算 SHA-256、逐块读取（`DesktopUploadFiles`），界面展示准备/上传进度/校验/已就绪/错误状态并支持移除与重试；消息发送时携带 `files[].receiptId`，发送成功后清理草稿，断线/切换会话时按共享状态机重置或恢复。
- **工作区与文件**：
  - 会话头部「文件」入口打开工作区文件浏览器（`SharedWorkspaceFileStore`，`file-downloads`）：目录列表、进入子目录、刷新，逐文件分块下载并做 SHA-256 完整性校验；支持另存为（保存对话框）与取消。
  - 文件预览：代码按共享 `WorkspaceCodePreviewSupport` 做语法高亮与行号显示；Markdown 支持「预览 / 源码」切换并加载其中引用的相对路径/远端图片；HTML 使用 JavaFX WebView 内置渲染（支持内联脚本与样式，注入与移动端一致的 CSP 并剥离外部脚本/样式表/远程资源地址）；PDF 使用 PDFBox 逐页渲染并提供翻页；音频/视频使用 JavaFX MediaPlayer 内置播放（播放/暂停、进度拖动、时间显示）；其他格式可调用系统默认应用打开。预览缓存位于 `<home>\cache\previews\<sha256>\`（`DesktopPreviewFiles`）。
  - 新建会话弹窗内「新建工作区…」进入目录选择器：通过 `directories` / `directory-create` / `workspace-create` 浏览远端目录、新建文件夹、在当前目录创建工作区并自动选中；工作区文件浏览器内也可在当前目录新建文件夹（`directory-create`）。
  - 图片附件预处理（`DesktopImageProcessing`）：限制最长边 1600px 并按体积预算压缩到约 3.5 MB 内（透明图保留 PNG，其余高质量 JPEG），支持文件选择、输入框 `Ctrl+V` 粘贴剪贴板图片（含浏览器复制的 `image/*` 流格式与 HTML `data:image/...;base64` 内联图片）、窗口拖拽文件（图片进入内联附件，其他文件走文件上传）。
  - 消息内 Markdown 图片（独立图片行与段落内联 `![alt](src)`）通过共享 `MarkdownImageReferences` 关联附件或 `SharedWorkspaceFileStore` 解析下载后内联显示；消息附件图片支持点击进入图库（上一张/下一张、序号与尺寸信息）；会话头部「图库」汇总当前会话已加载的图片附件并提供总览与图库浏览。
- **插件管理**：侧栏「插件」入口（`DesktopPluginCatalog` 解析 `plugin-catalog`）：官方插件/已安装插件分组展示、启用/停用（`plugin-bundle-set-enabled` / `plugin-entry-set-enabled`，基于共享 `SharedPluginToggle` 的确认语义与超时刷新）、插件详情（`plugin-detail` Markdown 说明与包含组件列表、组件启用/停用）、检查更新与更新流程（`plugin-updates-v1`：`plugin-versions` / `plugin-update` 状态、安装日志、更新结果与恢复结果提示）。
- **定时任务**：侧栏「定时任务」入口（`schedule-list` / `schedule-catalog`）：按状态筛选（全部/运行中/已暂停）、刷新、新建（`schedule-create`）、编辑（`schedule-edit` / 兼容 `schedule-update`）、暂停/恢复、立即运行（`schedule-run`）、删除；时间规则复用共享 `ScheduleTimingEditor`（单次/每天/每周/每小时/每 N 分钟/每月/高级 cron 或 DTSTART+RRULE 校验与 JSON 生成），支持选择时区与新建时的执行位置（首次新建会话/每次新建会话/当前会话）。
- **会话信息抽屉**：会话信息、模型切换与思考强度、设为默认模型、权限选项切换、上下文占用进度条、token 用量、回合/步骤/耗时统计、刷新。
- **设置**：浅色/深色/跟随系统主题、应用字号 85%–140%、桌面通知开关、显示思考过程/上下文消息、默认发送模式（排队/插话）；存储与诊断分组展示缓存占用（附件缓存/预览缓存/上传草稿）、支持刷新与清理缓存、导出诊断日志（连接状态、能力列表、设置与最近事件，不含 token）；配置持久化。
- **输入**：多行输入框、Enter 发送 / Shift+Enter 换行、图片附件（最多 4 张，单张约 3.5 MB 内，移除预览）、发送模式切换、停止生成按钮。
- **桌面通知**：通过系统托盘气泡在非当前会话完成回复、Agent 提问或请求工具审批时提醒。

## 测试与验证

```bat
gradlew.bat :desktopApp:test
```

包含 9 个测试：

- `DesktopHostStoreTest`：主机档案持久化、重新配对地址合并、DPAPI 加密 token 落盘（配置文件中无明文）、设置钳制、删除主机清理凭据、设备 ID 稳定、加解密往返。
- `MarkdownParserTest`：块级解析（标题/列表/任务/表格对齐/引用/代码块）与流式未闭合代码围栏。
- `DesktopAppControllerIntegrationTest`：使用 OkHttp `MockWebServer` 充当真实 WebSocket 网关，端到端驱动桌面控制器：配对 → token 保存 → `hello` 双通道 → 工作区/会话/主机目录 → 历史与投影 → 发送消息与流式文本归并 → 提问回答 → 审批 → 置顶/服务端搜索 → Agent 预设切换 → 斜杠命令目录与执行 → 排队消息 → 工作区改动摘要/diff → 文件上传（open/chunk/finish 回执与消息携带 `files`） → 附件解码 → 模型/权限/用量/统计 → 切换模型/权限/保存默认模型 → 新建会话/重命名/归档 → 断开连接；并覆盖工作区文件浏览/分块下载/SHA-256 校验/预览/另存为、新建文件夹与新建工作区、目录选择器、HTML 预览资源清理、PDF 渲染与音频识别、图片缩放压缩预处理、Markdown 图片行与内联图片解析、Markdown 文件预览相对路径图片、会话图库入口、浏览器 HTML 剪贴板图片提取、插件目录/启停/详情/版本检查与更新流程、定时任务列表/创建/暂停/运行/删除/更新、缓存统计清理与诊断日志导出、回合耗时状态。
- `DesktopRenderersTest`：HTML 清理器保留内联脚本并移除外部资源/注入 CSP；JavaFX WebView 与 MediaPlayer 在本机实际初始化并能就绪播放 WAV。

另提供可选的真实窗口冒烟验证（验证用代码位于 `SmokeDriver.kt`，仅当设置 `WHALENESS_DESKTOP_SMOKE_DIR` 时启用）：

```bash
cd desktopApp/tests && npm install   # 仅安装 ws，用于 mock-gateway.js
node mock-gateway.js 18877
# 另开终端：
WHALENESS_DESKTOP_HOME=<临时目录> \
WHALENESS_DESKTOP_SMOKE_DIR=<截图输出目录> \
WHALENESS_DESKTOP_SCENARIO=chat \
WHALENESS_DESKTOP_SHOT=chat.png \
WHALENESS_DESKTOP_SEED_ENDPOINT=ws://127.0.0.1:18877/ws \
WHALENESS_DESKTOP_SEED_TOKEN=e2e-token \
WHALENESS_DESKTOP_SEED_GATEWAY_ID=3f8d9f8e-5d2b-4bd8-9c3e-6a5c1d2e3f4a \
gradlew.bat :desktopApp:run
```

支持场景：`onboarding`、`pair`、`welcome`、`chat`、`settings`、`hosts`、`new-session`、`create-flow`、`light-chat`。本轮已实际运行并截图核验了引导页、配对成功欢迎页、深色/浅色会话页、审批卡片 + 信息抽屉、设置/主机/新建会话弹窗以及新建会话发送消息流程。

## 数据位置

- 配置/主机档案/token：`%APPDATA%\WhalenessDesktop\config.json`（可用 `WHALENESS_DESKTOP_HOME` 重定向）。
- 附件缓存：`<home>\cache\attachments\`。
- 文件预览缓存：`<home>\cache\previews\<sha256>\`。
- Provider API Key 始终由 Harness Host 管理，本客户端不保存。

## 当前未包含的能力（相对 Android / iOS）

以下能力在移动端已有共享 Store 或原生实现，桌面端尚未接入：

**会话与协作**
- 智能体团队（`SharedTeamStore`）：成员列表、Lead/子 Agent 切换、任务看板、团队模式开关、子代理会话只读/续聊校验。桌面端目前已按 Android/iOS 规则在历史列表隐藏子代理会话，但还没有团队/成员入口可以进入它们。
- 归档会话查看与恢复、批量归档、离线本地搜索（服务端全文搜索已接入）。
- 默认 Provider/模型/权限配置页（`defaults` / `set-default` / `providers`）、目标与待办（`goal` / `tasks` 投影）。
- `assistant-stream-v1` 独立流与 `session-snapshot` / `session-stream-reset` 断线恢复；桌面端订阅时使用经典 `event` 增量流（`assistant/chunk` / `assistant/message`）。

**工作区与文件**
- 工作区文件树内暂不支持删除/重命名文件：当前 `dsh-mobile-v1` 网关协议未提供对应请求类型；新建文件夹、浏览、下载、预览均已支持。
- APK 安装（Android）、工作区文件树内直接编辑保存文件。
- PDF/音视频预览依赖 JavaFX 运行时与对应格式的原生编解码器；不支持的编码会显示错误并仍可用系统默认应用打开。HTML 预览不加载外部资源，内联脚本若发起网络请求会被 CSP 拦截。

**扩展与设备能力**
- Bot 模式（`SharedBotStore` / `bot-v1`）：Bot 列表、私聊/群聊、提醒、角色创建与编辑、记忆、角色定时任务、@ 引用。
- 插件：官方能力配置项仅展示命名空间与说明，暂不支持在桌面端修改 Host 配置值；官方/已安装插件的管理、详情与更新已接入。
- 定时任务：执行记录/运行轨迹（`schedule-history`）与旧版 `schedule-delete-inactive` 批量清理入口尚未接入；列表、创建、编辑、暂停/恢复、运行与删除已接入。
- 语音输入（`SharedVoiceInputStore`、`speech-input-v1`，按住说话/ASR/取消/草稿冲突）与语音输出（`SharedSpeechOutputStore`）。
- 设备连接器（`SharedDeviceConnectors` / `device-tools-v1`）：日历、提醒、联系人、位置、地图、音乐等；Android 分享入口/相机拍照。
- 内嵌 Tailscale 节点（`tsnetgo`）与隧道配置页；桌面端直接连接给定地址，依赖系统网络/VPN。
- 网络诊断面板（RTT/流量探针与图表，`monitorNetworkDiagnostics`）与连接诊断详情。

**交互式内容与桌面体验**
- 交互式 GenUI 卡片仅做兼容展示，不支持点击/提交等交互操作；Markdown 代码块已支持语法高亮，数学公式未排版（按文本显示）。
- 消息时间线增强：工具标签映射与活动分组（`TrajectoryProjection` / `ConversationDisplayGroups`）、消息选择工具栏（多选复制/转发）、表格已支持全屏与导出 CSV。
- 图片附件：摄像头拍照（桌面端不适用）。
- 设置项：多语言（Android/iOS 使用 `UiMessage` 本地化，桌面端目前硬编码中文）、完整字号设置与预览、界面特效开关、隐私政策弹窗。
- 离线能力：Room 历史缓存/离线搜索/离线目录恢复/后台预取（共享 Room 数据库已能为 JVM 编译，但桌面端尚未接入 `SharedChatHistoryCache`）。
- 应用更新检查/下载提示、安装包（NSIS/MSI）与签名发布流程。
