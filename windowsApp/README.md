# Whaleness for Windows

基于现有 `shared` / `androidApp` / `DeepSeekHarnessMobile` 的协议与交互参考实现的 Windows 桌面客户端，使用 **Electron + 原生 JavaScript**（无前端构建步骤）。

它通过 `dsh-plugin-mobile-gateway` 的 `dsh-mobile-v1` WebSocket 协议连接 DeepSeek Harness，与 Android / iOS 共用同一套配对、双通道握手、会话与对话事件模型。

## 运行

要求：Windows 10/11、Node.js 20+（已在 Node 24 与 Electron 44.11.5 下验证）。

```bash
cd windowsApp
npm install
npm start
```

也可以直接双击 `start.bat`。

> 如果 Electron 二进制下载缓慢，可以先设置镜像再安装：
> `set ELECTRON_MIRROR=https://npmmirror.com/mirrors/electron/ && npm install`

首次启动进入配对引导页：在桌面端 DeepSeek Harness 的 WebUI 中打开移动端配对，复制配对内容（Base64URL 文本），粘贴后点击「配对并连接」。

## 已实现功能

- **主机与配对**：version 2 配对内容校验（严格 Base64URL、过期时间、网关 UUID、地址白名单与公网 `wss://` 校验）、一次性配对码换取长期设备 token、多主机列表/切换/别名/首选地址（局域网 / Tailscale / 公网）、手动断开与自动重连（指数退避、候选地址轮换）。
- **协议连接**：`X-DSH-Device-ID` / `X-DSH-Device-Name` / `X-DSH-Channel` 头、`dsh-pair.*` 子协议配对、`split-channels` 控制/会话双通道（旧网关自动退回单连接）、30 秒级心跳与 80 秒失联检测、`gatewayId` 身份一致性校验、401 / WebSocket 4003 鉴权失败终止重试并提示重新配对。
- **工作区与会话**：工作区/会话列表、按工作区分组、本地搜索、新建会话（选择工作区）、重命名、归档、运行中状态、置顶会话优先排序、子代理标记。
- **实时对话**：订阅会话、历史分页（`history` + `beforeSeq` 向上加载）、实时 `event` 增量、流式文本与思考过程、`assistant/message` 最终归并、工具调用参数/结果卡片（含退出码失败判定）、状态行（重试、取消、失败）、`deliverables/presented` 文件卡片、图片附件（按 `attachmentId` 按需拉取）。
- **Markdown 渲染**：代码块（语言标签、复制按钮）、表格、列表/任务列表、引用、标题、链接（仅允许 http/https/mailto 并交给系统浏览器打开）、行内代码与加粗/斜体/删除线；所有 HTML 均先转义。
- **交互式 Agent 流程**：Human Question 多选/单选/自定义回答、提交与取消；工具审批卡片（允许一次 / 拒绝）、中文 `displayReason` 优先展示。
- **会话信息抽屉**：会话基本信息、模型切换与思考强度、默认模型保存、权限选项（`read-only` / `workspace-write` / `danger-full-access`）、上下文占用进度、token 用量、回合/步骤/耗时统计。
- **桌面体验**：浅色/深色/跟随系统主题、应用字号缩放（85%–140%，含 Ctrl+= / Ctrl+- / Ctrl+0 菜单快捷键）、Windows 原生标题栏按钮叠加（`titleBarOverlay`）、系统桌面通知（后台回复完成、提问、工具审批）、图片灯箱预览、剪贴板粘贴配对、设置与主机管理弹窗。

## 与移动端对齐的协议细节

| 项目 | 实现 |
| --- | --- |
| 连接地址 | 优先 `preferredEndpoint` → 最近成功地址 → 配对返回的其他候选地址；失败自动切换 |
| 握手 | 控制通道 `hello` 后若能力含 `split-channels`，再以长期 token 打开 `X-DSH-Channel: conversation` 通道 |
| 通道分流 | `message` / `history` / `subscribe` / `unsubscribe` 走会话通道，其余（`question-answer`、`approval-response`、`attachment`、`models` 等）走控制通道；会话通道未就绪时缓冲至多 64 条 |
| 配对 | `Sec-WebSocket-Protocol: dsh-mobile-v1, dsh-pair.<code>`，收到 `paired` 后保存 token 并在同一连接等待 `hello` |
| 会话事件 | `user/message`、`assistant/chunk`（text/reasoning/tool-call delta）、`assistant/message`、`tool/call`、`tool/result`、`turn/start`、`turn/end`、`assistant/attempt`、`llm/retry*`、`command/run`、`command/done`、`compaction/*`、`deliverables/presented` |
| 历史合并 | 按 `seq` 去重后重建投影，实时尾部与历史页共存；缺失 `turn/step` 的旧事件回退到最近同类流 |
| 鉴权失败 | HTTP 401 / WebSocket 4003 时删除本机 token、停止重连并提示重新配对；503 / 4004 保留凭据并自动重连 |

核心逻辑位置：

- `electron/pairing.js`：配对内容解析、地址/身份校验与地址合并（与 `shared` 的 `GatewayPairingPayloadParser` / `GatewayIdentity` 同语义）。
- `electron/gateway-client.js`：WebSocket 传输、双通道、重连、心跳与连接状态机。
- `renderer/protocol.js`：`RawSessionEvent` 归一化、`ConversationState` 增量投影、失败文本与工具结果判定。
- `renderer/app.js`：界面状态、IPC、帧路由与所有视图渲染。
- `renderer/markdown.js`：轻量 Markdown 渲染器。

## 数据与安全

- 配置与主机档案保存在 `%APPDATA%\Whaleness\config.json`（测试可用 `WHALENESS_USER_DATA` 重定向）。
- 设备 token 通过 Electron `safeStorage`（Windows DPAPI）加密保存；系统不支持时退回 Base64 编码并在文件中标记。
- 设备 ID 首次启动生成 UUID v4 并持久化。
- 渲染进程启用 `contextIsolation`、关闭 `nodeIntegration`，并设置 CSP：渲染层不直接访问网络，所有网关请求经 preload 暴露的受控 API 交给主进程。
- Provider API Key 始终由 Harness Host 管理，本客户端不保存。

## 测试与验证

```bash
cd windowsApp
npm test                    # 12 项：配对/地址校验、对话投影、Markdown、Mock 网关连接与鉴权失败
node tests/e2e-smoke.js     # 启动 Mock Gateway + Electron，端到端驱动界面并输出 .smoke/e2e-chat.png
```

端到端脚本验证了：自动连接、工作区/会话列表、历史加载、发送消息、流式文本/思考/工具卡片、图片附件拉取、Multi-question 回答、工具审批卡片、模型/权限/用量信息抽屉，并检查渲染结果与截图。

## 目录结构

```
windowsApp/
  electron/
    main.js            主进程：窗口、菜单、IPC、通知、持久化入口
    preload.js         contextBridge 受控 API
    gateway-client.js  WebSocket 连接与双通道状态机
    pairing.js         配对内容与地址校验
    store.js           配置/档案/token 安全存储
    assets/            应用图标（icon.ico / icon.png）
  renderer/
    index.html         页面骨架
    styles.css         深浅色主题与布局
    app.js             视图、事件与帧处理
    protocol.js        事件归一化与对话投影
    markdown.js        Markdown 渲染
    assets/            品牌标识与海面背景
  scripts/make-icon.js 由品牌 SVG 重新生成图标
  tests/               单元测试、Mock 网关与端到端脚本
  start.bat            双击启动
```

## 当前未包含的能力

这次实现聚焦于「连接、会话与实时对话」主链路，以下移动端能力尚未移植：

- 工作区文件浏览 / 下载 / 代码预览、PDF 等非图片附件预览
- 文件上传（`file-upload-v1`，当前仅支持图片附件）
- 斜杠命令、语音输入（`speech-input-v1`）、Bot 模式（`bot-v1`）、设备连接器、团队模式
- 插件管理、定时任务、工作区变更评审、Markdown 数学公式、GenUI 卡片
- 本地历史缓存与离线搜索、应用自动更新

另外，当前脚本以开发方式运行（`npm start`），未附带安装包构建配置；如需分发可接入 `electron-builder` 生成 NSIS 安装包或便携版 zip。
