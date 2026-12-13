import "@mariozechner/mini-lit/dist/ThemeToggle.js";
import "./app.css";

import { html, render, nothing } from "lit";
import { icon } from "@mariozechner/mini-lit";
import { ChevronDown, Plus, History, PanelLeftClose, Menu, Code2, GitFork, Download, Pencil, Info, Send, Compass, Settings, BarChart3 } from "lucide";

import type { AgentMessage } from "@mariozechner/pi-agent-core";
import type { ToolResultMessage } from "@mariozechner/pi-ai";

import {
  MessageList,
  MessageEditor,
  StreamingMessageContainer,
} from "@mariozechner/pi-web-ui";

void MessageList;
void MessageEditor;
void StreamingMessageContainer;
import type {
  ClientMessage,
  ServerMessage,
  ModelInfo,
  SerializedAgentState,
  SessionListItem,
} from "../shared/protocol.js";

import * as debug from "./panels/debug.js";
import * as treePanel from "./panels/tree.js";
import * as statsPanel from "./panels/stats.js";
import * as settingsPanel from "./panels/settings.js";
import * as contextPanel from "./panels/context.js";
import * as insightsPanel from "./panels/insights.js";
import * as extensionsPanel from "./panels/extensions.js";
import * as workspacesPanel from "./panels/workspaces.js";
import { initRuntime } from "./runtime.js";
import { truncateText } from "./utils.js";

// ── State ──

let ws: WebSocket | null = null;
let connected = false;
let messages: AgentMessage[] = [];
let isStreaming = false;
let streamingMessage: AgentMessage | null = null;
let currentModel: ModelInfo | undefined;
let thinkingLevel = "off";
let hideThinkingBlock = false;
let availableModels: ModelInfo[] = [];
let errorMessage: string | undefined;
// 最近一次用户发出的文本 —— 错误块的「Retry」重发它。
let lastPromptText = "";

// ── 等 agent 结果的静默钟 ──
// 唯一的判据：**run 在跑、但最近 DOTS_DELAY_MS 内没有任何增量到达** ⇒ 亮三点。
// 这一条同时覆盖了「首个 token 未到」「工具在跑」「工具跑完到下一轮首个 token 之间那段
// 模型延迟」「自动重试退避」「压缩」全部静默窗口 —— 也就是 pi-web-ui 那个 2×4 流式光标
// 此前出现过的所有位置（光标本身已由 app.css 全局藏掉，三点是唯一的等待指示）。
// 200ms 同时也是防闪阈值：首段/下一个增量在 200ms 内到达时，三点根本不亮（而不是亮一下
// 再消失）。
const DOTS_DELAY_MS = 200;
/** 最近一次「有事发生」（run 开始 / 任一增量）的时刻。 */
let lastActivityAt = 0;
let silenceTimer: ReturnType<typeof setTimeout> | null = null;

/** 此刻是否处于「静默等待」。 */
function waitingSilent(): boolean {
  return isStreaming && performance.now() - lastActivityAt >= DOTS_DELAY_MS;
}

/** 排一次「静默满点」的重绘，让三点到点自己亮出来；已经静默就无需排（三点正亮着）。 */
function syncSilenceTimer(): void {
  if (silenceTimer !== null) {
    clearTimeout(silenceTimer);
    silenceTimer = null;
  }
  if (!isStreaming) return;
  const elapsed = performance.now() - lastActivityAt;
  if (elapsed >= DOTS_DELAY_MS) return;
  silenceTimer = setTimeout(() => {
    silenceTimer = null;
    renderApp();
  }, DOTS_DELAY_MS - elapsed);
}

/** 记一次活动（run 开始 / 任一增量）：把静默钟归零；三点若正亮着，立刻收掉。 */
function noteActivity(): void {
  const wasWaiting = waitingSilent();
  lastActivityAt = performance.now();
  syncSilenceTimer();
  if (wasWaiting) renderApp();
}
let showModelDropdown = false;
let modelFilter = "";
let toolNames: string[] = [];
let currentSessionId = "";
let currentSessionName: string | undefined;
let sidebarOpen = false;
let sessionList: SessionListItem[] = [];
let sessionsLoading = false;
// 批 22（W15）：渐进扫描进度（null ⇒ 非扫描中/无发布点帧）
let sessionsProgress: { loaded: number; total: number } | null = null;
let sessionFilter = "";
let notice = "";
let exportPath = "";

// ── WebSocket ──

let wsPort: number | null = null;
let requiresAuth = false;
const urlToken = new URLSearchParams(location.search).get("token");
let token = urlToken || localStorage.getItem("pi-java-web-token") || "";
if (urlToken) localStorage.setItem("pi-java-web-token", urlToken);

// pi-java-web: static and WS run on different ports; discover the WS port via /api/config.
async function getWsUrl(): Promise<string> {
  if (wsPort === null) {
    try {
      const res = await fetch("/api/config");
      const cfg = await res.json();
      wsPort = cfg.wsPort ?? 0;
      requiresAuth = cfg.requiresAuth === true;
    } catch {
      wsPort = 0;
    }
  }
  if (requiresAuth && !token) {
    token = window.prompt("Enter gateway token (printed in the server terminal):") || "";
    if (token) localStorage.setItem("pi-java-web-token", token);
  }
  const proto = location.protocol === "https:" ? "wss:" : "ws:";
  const host = wsPort ? `${location.hostname}:${wsPort}` : location.host;
  const qs = token ? `?token=${encodeURIComponent(token)}` : "";
  return `${proto}//${host}/api/ws${qs}`;
}

function connectWs() {
  void getWsUrl().then((url) => {
    ws = new WebSocket(url);
    ws.onopen = () => {
      connected = true;
      send({ type: "getModels" });
      send({ type: "getState" });
      send({ type: "getSettings" });
      send({ type: "listDir", path: "" });
      send({ type: "gitStatus" });
      send({ type: "workspaceCommand", action: "list" });
      renderApp();
    };

    ws.onclose = () => {
      connected = false;
      ws = null;
      renderApp();
      setTimeout(connectWs, 2000);
    };

    ws.onerror = () => {
      ws?.close();
    };

    ws.onmessage = (ev) => {
      const msg = JSON.parse(ev.data) as ServerMessage;
      if (msg.type === "agentEvent") {
        console.log("[ws<-server]", msg.event?.type, JSON.stringify(msg.event || {}).slice(0, 160));
      } else {
        console.log("[ws<-server]", msg.type);
      }
      handleServerMessage(msg);
    };
  });
}

function applyThemeSetting(theme?: string) {
  if (theme !== "dark" && theme !== "light") return;
  const toggle = document.querySelector("theme-toggle") as
    | (HTMLElement & { setTheme?: (t: string) => void })
    | null;
  if (toggle?.setTheme) {
    toggle.setTheme(theme);
  } else {
    localStorage.setItem("theme", theme);
    document.documentElement.classList.toggle("dark", theme === "dark");
  }
}

function syncThemeToggle() {
  queueMicrotask(() => {
    const theme = localStorage.getItem("theme");
    if (theme === "dark" || theme === "light") {
      send({ type: "setSetting", key: "theme", value: theme });
    }
  });
}

function stripThinkingBlocks(message: AgentMessage | null): AgentMessage | null {
  if (!hideThinkingBlock || !message) return message;
  const content = (message as any).content;
  if (!Array.isArray(content)) return message;
  const filtered = content.filter((block: any) => block?.type !== "thinking");
  if (filtered.length === content.length) return message;
  return { ...(message as any), content: filtered } as AgentMessage;
}

function visibleMessages(): AgentMessage[] {
  if (!hideThinkingBlock) return messages;
  return messages
    .map((m) => stripThinkingBlocks(m) as AgentMessage)
    .filter((m) => {
      const content = (m as any).content;
      return (m as any).role !== "assistant" || !Array.isArray(content) || content.length > 0;
    });
}

function send(msg: ClientMessage) {
  if (ws?.readyState === WebSocket.OPEN) {
    ws.send(JSON.stringify(msg));
  }
}

function handleServerMessage(msg: ServerMessage) {
  switch (msg.type) {
    case "ready":
      break;

    case "stateSync":
      applyStateSync(msg.state);
      break;

    case "agentEvent":
      handleAgentEvent(msg.event);
      break;

    case "models":
      availableModels = msg.models;
      if (msg.current) currentModel = msg.current;
      if (msg.thinkingLevel) thinkingLevel = msg.thinkingLevel;
      renderApp();
      break;

    case "modelChanged":
      currentModel = msg.model;
      thinkingLevel = msg.thinkingLevel;
      renderApp();
      break;

    case "error":
      errorMessage = msg.message;
      renderApp();
      // 不再 5 秒自动消失：错误块带「Retry」，自动消失会让那个按钮失效。
      break;

    case "sessions":
      sessionList = msg.sessions;
      currentSessionId = msg.currentSessionId;
      sessionsLoading = false;
      sessionsProgress = null;
      renderApp();
      break;

    // 批 22（W15）：渐进发布帧——边扫边渲染（pi 选择器渐进填充对位）
    case "sessionsProgress":
      sessionList = msg.sessions;
      sessionsProgress = { loaded: msg.loaded, total: msg.total };
      renderApp();
      break;

    case "sessionChanged":
      currentSessionId = msg.sessionId;
      renderApp();
      break;

    // ── Stage D：会话控制 ──
    case "sessionNameChanged":
      currentSessionId = msg.sessionId;
      currentSessionName = msg.name;
      renderApp();
      break;

    // ── Stage B：文件 / git（debug 面板）──
    case "dirListing":
      debug.onDirListing(msg.path, msg.entries);
      workspacesPanel.onDirListing(msg.path, msg.entries);
      break;

    case "fileContent":
      debug.onFileContent(msg.path, msg.content);
      break;

    case "gitStatusResult":
      debug.onGitStatusResult(msg.repo, msg.reason, msg.status);
      break;

    case "gitDiffResult":
      debug.onGitDiffResult(msg.file, msg.diff);
      break;

    case "gitHistoryResult":
      debug.onGitHistoryResult(msg.commits);
      break;

    // ── Stage C：终端 / 导出 / skills ──
    case "bashResult":
      debug.onBashResult(msg);
      break;

    case "skills":
      debug.onSkills(msg.skills);
      break;

    case "exportPath":
      exportPath = msg.path;
      notice = `Exported to ${msg.path}`;
      renderApp();
      setTimeout(() => { notice = ""; renderApp(); }, 8000);
      break;

    // ── Phase 1：会话历史 / 树 ──
    case "tree":
      treePanel.onTree(msg);
      break;

    // ── Phase 2：会话统计 ──
    case "sessionStats":
      statsPanel.onSessionStats(msg);
      break;

    // ── Context 面板：上下文洞察 ──
    case "contextInsights":
      contextPanel.onReport(msg.report);
      break;

    // ── Insights 页：跨会话洞察 ──
    case "sessionInsights":
      insightsPanel.onSessionInsights(msg.report);
      break;

    // ── Phase 3：设置 ──
    case "settingsState":
      settingsPanel.onSettingsState(msg.settings);
      applyThemeSetting(msg.settings.theme);
      hideThinkingBlock = msg.settings.hideThinkingBlock === "true";
      renderApp();
      updateStreamingContainer(streamingMessage, isStreaming);
      break;

    // ── 扩展面板：已加载 / 已安装扩展清单 ──
    case "extensions":
      extensionsPanel.onExtensions(msg.extensions);
      break;

    case "workspaceList":
      workspacesPanel.onWorkspaceList(msg);
      break;
  }
}

function applyStateSync(state: SerializedAgentState) {
  console.log("[stateSync] messages=", state.messages.length, "| sessionId=", state.sessionId);
  messages = state.messages;
  isStreaming = state.isStreaming;
  streamingMessage = state.streamingMessage || null;
  thinkingLevel = state.thinkingLevel;
  toolNames = state.tools;
  if (state.model) currentModel = state.model;
  if (state.errorMessage) errorMessage = state.errorMessage;
  currentSessionId = state.sessionId;
  currentSessionName = state.sessionName;
  // 状态快照即会话建立/切换的权威点：同时刷新 Context 面板（header 占用条）
  // 与扩展面板（换会话后已加载扩展会变）。
  contextPanel.onSessionChanged();
  extensionsPanel.onSessionChanged();
  renderApp();
}

function handleAgentEvent(event: any) {
  switch (event.type) {
    case "agent_start":
      isStreaming = true;
      lastActivityAt = performance.now();   // run 开始＝一次活动 ⇒ 静默钟从头起算
      renderApp();
      break;

    case "agent_end":
      isStreaming = false;
      streamingMessage = null;
      if (event.messages) {
        // agent_end 携带完整累计 transcript（后端 AgentEnd 权威收口）——整表替换，
        // 而非按 (role,timestamp) 去重追加：序列化消息不含 timestamp，去重会把
        // 新回合的 user/assistant 误判为重复而丢弃（最后一组不回显，需刷新才显示）。
        console.log("[agent_end] REPLACING messages: incoming=",
          event.messages.length, "| prev=", messages.length, "| willRetry=", event.willRetry);
        messages = event.messages;
      } else {
        // 关键诊断：agent_end 没有 messages 字段 → 前端保留旧列表，
        // streaming 容器被清空 → 本回合输出消失（症状 2）。
        console.warn("[agent_end] NO messages field in payload! prev=", messages.length);
      }
      updateStreamingContainer(null, false);
      contextPanel.onAgentEnd();
      renderApp();
      break;

    case "message_start":
      renderApp();
      break;

    case "message_update":
      streamingMessage = event.message;
      updateStreamingContainer(event.message, true);
      // 增量＝活动：重置静默钟（三点若正亮着会就此收掉）。容器自己更新文字，
      // 故这里不重绘整个 app —— 只有三点可见性真的变了才重绘。
      noteActivity();
      break;

    case "message_end":
      // 即时回显 user 消息（后端 run 启动即发 message_end，对齐 pi）。
      // 直接追加而非按 timestamp 去重：wire 序列化不含 timestamp（都为
      // undefined），去重会把后续轮次的新 user 消息误判为已存在而丢弃；
      // 且 message_end 必先于 agent_end（整表赋值）到达，不会重复。
      if (event.message && event.message.role === "user") {
        console.log("[message_end] user echo ->", event.message.content);
        messages = [...messages, event.message];
      }
      // assistant 的 message_end 即入稳定列表：多 turn run 在 turn 间隙
      //（工具执行、下一轮 thinking）容器已清、agent_end 尚未到，不追加则
      // 已生成文本整段消失（真空期）。agent_end 随后整表替换为权威转录，
      // 不会重复；toolResult 仍归 turn_end（按 toolCallId 判重）追加。
      if (event.message && event.message.role === "assistant") {
        messages = [...messages, event.message];
      }
      streamingMessage = null;
      updateStreamingContainer(null, true);
      renderApp();
      break;

    case "turn_start":
      renderApp();
      break;

    case "turn_end":
      if (event.toolResults) {
        for (const tr of event.toolResults) {
          const existing = messages.findIndex(
            (m: any) => m.role === "toolResult" && m.toolCallId === (tr as ToolResultMessage).toolCallId
          );
          if (existing === -1) {
            messages = [...messages, tr];
          }
        }
      }
      renderApp();
      break;

    case "tool_execution_start":
    case "tool_execution_update":
    case "tool_execution_end":
      // 工具事件**不算活动** —— 它们不带来内容增量，静默钟照跑，故「工具在跑」这一段
      // 会自然落到三点上（点由静默到点时的重绘亮出，这里只是顺带重绘）。
      renderApp();
      break;

    case "bashOutput":
      debug.onBashOutput(event.delta || "");
      break;
  }
}

function updateStreamingContainer(message: AgentMessage | null, streaming: boolean) {
  const container = document.querySelector("streaming-message-container") as StreamingMessageContainer | null;
  if (container) {
    const visible = stripThinkingBlocks(message);
    container.isStreaming = streaming;
    container.setMessage(visible, !streaming);
  }
}

// ── User actions ──

function handleSend(input: string) {
  if (!input.trim() || isStreaming) return;
  lastPromptText = input;
  // DEBUG: 前端本地不追加 user 消息；可见性完全依赖 agent_end 携带全量 messages。
  // 若 agent_end 无 messages 字段，本回合 user+assistant 两帧都会从列表消失。
  console.log("[send] prompt=", input, "| messages.len=", messages.length, "| isStreaming=", isStreaming);
  send({ type: "prompt", text: input });

  const editor = document.querySelector("message-editor") as MessageEditor | null;
  if (editor) {
    editor.value = "";
    editor.attachments = [];
  }
}

/** 错误块的「Retry」：清掉错误、重发最近一条用户文本。 */
function handleRetry() {
  if (isStreaming || !lastPromptText) return;
  errorMessage = undefined;
  handleSend(lastPromptText);
}

function handleAbort() {
  send({ type: "abort" });
}

function handleModelSelect(model: ModelInfo) {
  send({ type: "setModel", provider: model.provider, modelId: model.id });
  showModelDropdown = false;
  renderApp();
}

function handleThinkingChange(level: string) {
  send({ type: "setThinkingLevel", level });
}

// ── Phase 2：followUp / steer ──

function editorValue(): string {
  const editor = document.querySelector("message-editor") as MessageEditor | null;
  return editor ? (editor as any).value || "" : "";
}

function clearEditor() {
  const editor = document.querySelector("message-editor") as MessageEditor | null;
  if (editor) {
    editor.value = "";
    editor.attachments = [];
  }
}

function handleFollowUp() {
  if (isStreaming) return;
  send({ type: "followUp", text: editorValue() });
  clearEditor();
}

function handleSteer() {
  if (isStreaming) return;
  send({ type: "steer", text: editorValue() });
  clearEditor();
}

// ── Stage C：导出 / 克隆（会话级，留在 main）──

function handleCloneSession() {
  send({ type: "clone" });
}

function handleExportHtml() {
  exportPath = "";
  send({ type: "exportHtml" });
}

// ── 会话侧栏 ──

function toggleModelDropdown() {
  showModelDropdown = !showModelDropdown;
  modelFilter = "";
  renderApp();
  if (showModelDropdown) {
    requestAnimationFrame(() => {
      document.getElementById("model-filter")?.focus();
    });
  }
}

function handleNewSession() {
  send({ type: "newSession" });
  closeSidebar();
}

function handleRenameSession() {
  const newName = window.prompt("Rename current session", currentSessionName || "");
  if (newName !== null && newName.trim()) {
    send({ type: "setSessionName", name: newName.trim() });
  }
}

function toggleSidebar() {
  sidebarOpen = !sidebarOpen;
  if (sidebarOpen) {
    sessionsLoading = true;
    send({ type: "getSessions" });
  }
  renderApp();
}

function closeSidebar() {
  sidebarOpen = false;
  // 批 22（W15）：picker 关闭 ⇒ 中止进行中的渐进扫描（pi AbortSignal 对位）
  if (sessionsLoading) {
    sessionsLoading = false;
    sessionsProgress = null;
    send({ type: "cancelSessions" });
  }
  renderApp();
}

function handleLoadSession(sessionPath: string) {
  send({ type: "loadSession", sessionPath });
  closeSidebar();
}

document.addEventListener("click", (e) => {
  if (showModelDropdown) {
    const dropdown = document.getElementById("model-dropdown");
    const trigger = document.getElementById("model-trigger");
    if (dropdown && !dropdown.contains(e.target as Node) && !trigger?.contains(e.target as Node)) {
      showModelDropdown = false;
      renderApp();
    }
  }
});

document.addEventListener("keydown", (e) => {
  if (e.key === "Escape" && sidebarOpen) {
    closeSidebar();
  }
  if ((e.ctrlKey || e.metaKey) && e.key === "Enter" && !isStreaming) {
    e.preventDefault();
    handleFollowUp();
  }
});

// ── Render ──

function buildToolResultsMap(): Map<string, ToolResultMessage> {
  const map = new Map<string, ToolResultMessage>();
  for (const msg of messages) {
    if ((msg as any).role === "toolResult") {
      map.set((msg as ToolResultMessage).toolCallId, msg as ToolResultMessage);
    }
  }
  return map;
}

function formatRelativeTime(isoDate: string): string {
  const date = new Date(isoDate);
  const now = new Date();
  const diffMs = now.getTime() - date.getTime();
  const diffMins = Math.floor(diffMs / 60000);
  if (diffMins < 1) return "just now";
  if (diffMins < 60) return `${diffMins}m ago`;
  const diffHours = Math.floor(diffMins / 60);
  if (diffHours < 24) return `${diffHours}h ago`;
  const diffDays = Math.floor(diffHours / 24);
  if (diffDays < 30) return `${diffDays}d ago`;
  return date.toLocaleDateString();
}

function sessionTitle(s: SessionListItem): string {
  if (s.name) return s.name;
  if (s.firstMessage) return truncateText(s.firstMessage, 60);
  return `Session ${s.id.slice(0, 8)}`;
}

interface SessionGroup {
  key: string;
  title: string;
  path?: string;
  sessions: SessionListItem[];
}

/** 按服务端标注的工作区分组；未登记工作区按 cwd 归为一组。 */
function groupSessions(sessions: SessionListItem[]): SessionGroup[] {
  const groups = new Map<string, SessionGroup>();
  for (const s of sessions) {
    const path = s.workspacePath || s.cwd;
    const key = s.workspaceId || `cwd:${path}`;
    let group = groups.get(key);
    if (!group) {
      group = { key, title: s.workspaceTitle || path || "Other", path, sessions: [] };
      groups.set(key, group);
    }
    group.sessions.push(s);
  }
  return Array.from(groups.values());
}

function renderSidebar() {
  return html`
    <div class="sidebar-inner h-full flex flex-col">
      ${workspacesPanel.renderWorkspaces()}
      <div style="display:flex;align-items:center;justify-content:space-between;padding:12px 14px;border-bottom:1px solid var(--border);flex-shrink:0">
        <span style="font-size:14px;font-weight:600;color:var(--foreground)">Sessions</span>
        <div style="display:flex;align-items:center;gap:4px">
          <button
            style="padding:6px;border-radius:6px;border:none;background:transparent;cursor:pointer;color:var(--foreground);display:flex"
            title="New session"
            @click=${handleNewSession}
            @mouseenter=${(e: Event) => (e.currentTarget as HTMLElement).style.background = 'var(--accent)'}
            @mouseleave=${(e: Event) => (e.currentTarget as HTMLElement).style.background = 'transparent'}
          >${icon(Plus, "sm")}</button>
          <button
            style="padding:6px;border-radius:6px;border:none;background:transparent;cursor:pointer;color:var(--foreground);display:flex"
            title="Rename session"
            @click=${handleRenameSession}
            @mouseenter=${(e: Event) => (e.currentTarget as HTMLElement).style.background = 'var(--accent)'}
            @mouseleave=${(e: Event) => (e.currentTarget as HTMLElement).style.background = 'transparent'}
          >${icon(Pencil, "sm")}</button>
          <button
            style="padding:6px;border-radius:6px;border:none;background:transparent;cursor:pointer;color:var(--foreground);display:flex"
            title="Clone session (fork)"
            @click=${handleCloneSession}
            @mouseenter=${(e: Event) => (e.currentTarget as HTMLElement).style.background = 'var(--accent)'}
            @mouseleave=${(e: Event) => (e.currentTarget as HTMLElement).style.background = 'transparent'}
          >${icon(GitFork, "sm")}</button>
          <button
            style="padding:6px;border-radius:6px;border:none;background:transparent;cursor:pointer;color:var(--foreground);display:flex"
            title="Export session as HTML"
            @click=${handleExportHtml}
            @mouseenter=${(e: Event) => (e.currentTarget as HTMLElement).style.background = 'var(--accent)'}
            @mouseleave=${(e: Event) => (e.currentTarget as HTMLElement).style.background = 'transparent'}
          >${icon(Download, "sm")}</button>
          <button
            style="padding:6px;border-radius:6px;border:none;background:transparent;cursor:pointer;color:var(--foreground);display:flex"
            title="Session info"
            @click=${statsPanel.toggleStats}
            @mouseenter=${(e: Event) => (e.currentTarget as HTMLElement).style.background = 'var(--accent)'}
            @mouseleave=${(e: Event) => (e.currentTarget as HTMLElement).style.background = 'transparent'}
          >${icon(Info, "sm")}</button>
          <button
            style="padding:6px;border-radius:6px;border:none;background:transparent;cursor:pointer;color:var(--foreground);display:flex"
            title="Close sidebar"
            @click=${closeSidebar}
            @mouseenter=${(e: Event) => (e.currentTarget as HTMLElement).style.background = 'var(--accent)'}
            @mouseleave=${(e: Event) => (e.currentTarget as HTMLElement).style.background = 'transparent'}
          >${icon(PanelLeftClose, "sm")}</button>
        </div>
      </div>

      <div class="px-3 py-2 border-b border-border">
        <input
          type="text"
          placeholder="Filter sessions..."
          class="w-full px-2 py-1 text-xs rounded border border-border bg-background text-foreground outline-none"
          .value=${sessionFilter}
          @input=${(e: Event) => { sessionFilter = (e.target as HTMLInputElement).value; renderApp(); }}
        />
      </div>

      <div class="flex-1 overflow-y-auto">
        ${sessionsLoading && sessionList.length === 0 ? html`
          <div style="display:flex;align-items:center;justify-content:center;padding:48px 0;color:var(--muted-foreground);font-size:13px">
            Loading sessions${sessionsProgress ? ` ${sessionsProgress.loaded}/${sessionsProgress.total}` : ""}...
          </div>
        ` : sessionList.length === 0 ? html`
          <div style="display:flex;align-items:center;justify-content:center;padding:48px 0;color:var(--muted-foreground);font-size:13px">
            No sessions yet
          </div>
        ` : (() => {
          const q = sessionFilter.trim().toLowerCase();
          const filtered = q
            ? sessionList.filter((s) =>
                sessionTitle(s).toLowerCase().includes(q)
                || (s.firstMessage || "").toLowerCase().includes(q)
                || s.id.toLowerCase().includes(q)
                || (s.workspaceTitle || "").toLowerCase().includes(q)
                || (s.workspacePath || "").toLowerCase().includes(q))
            : sessionList;
          if (filtered.length === 0) {
            return html`
              <div style="display:flex;align-items:center;justify-content:center;padding:48px 0;color:var(--muted-foreground);font-size:13px">
                No matching sessions
              </div>
            `;
          }
          return groupSessions(filtered).map((group) => html`
            <div class="session-group">
              <div class="session-group-header" title=${group.path || ""}>
                <span class="session-group-title">${group.title}</span>
                <span class="session-group-count">${group.sessions.length}</span>
              </div>
              ${group.path ? html`
                <div class="session-group-path" title=${group.path}>${group.path}</div>
              ` : nothing}
              ${group.sessions.map((s) => html`
                <button
                  class="session-item ${s.id === currentSessionId ? 'active' : ''}"
                  @click=${() => handleLoadSession(s.path)}
                >
                  <div class="session-item-title">${sessionTitle(s)}</div>
                  ${s.name && s.firstMessage ? html`
                    <div class="session-item-preview">${truncateText(s.firstMessage, 80)}</div>
                  ` : nothing}
                  <div class="session-item-meta">
                    <span>${s.messageCount} messages</span>
                    <span>${formatRelativeTime(s.modified)}</span>
                  </div>
                </button>
              `)}
            </div>
          `);
        })()}
      </div>
    </div>
  `;
}

function renderApp() {
  const app = document.getElementById("app");
  if (!app) return;

  const toolResultsById = buildToolResultsMap();
  // run 在跑、但静默满 DOTS_DELAY_MS ⇒ 亮三点（覆盖首段未到、工具在跑、工具跑完到下一轮
  // 首个 token 之间、重试退避、压缩 —— 见文件头「静默钟」那段）。这是全 UI 唯一的等待指示。
  const waiting = waitingSilent();
  syncSilenceTimer();
  const appHtml = html`
    <!-- Mobile sidebar overlay -->
    <div
      class="sidebar-overlay ${sidebarOpen ? 'open' : ''}"
      @click=${closeSidebar}
    ></div>

    <!-- Sidebar panel -->
    <div class="sidebar-panel ${sidebarOpen ? 'open' : ''}">
      ${renderSidebar()}
    </div>

    <!-- Main content -->
    <div class="main-content flex flex-col h-full bg-background text-foreground min-w-0 flex-1">
      <!-- Header -->
      <div class="flex items-center gap-2 px-3 py-2 border-b border-border shrink-0 overflow-visible">
        <button
          class="p-1.5 rounded hover:bg-accent transition-colors shrink-0"
          title="${sidebarOpen ? 'Close sidebar' : 'Open sessions'}"
          @click=${toggleSidebar}
        >
          ${sidebarOpen ? icon(PanelLeftClose, "sm") : icon(Menu, "sm")}
        </button>

        <span class="font-semibold text-sm shrink-0 hidden sm:inline">Pi Web UI</span>

        <span class="text-[10px] px-1.5 py-0.5 rounded-full shrink-0 ${connected ? 'bg-green-500/20 text-green-400' : 'bg-red-500/20 text-red-400'}">
          ${connected ? "Connected" : "Disconnected"}
        </span>
        ${isStreaming ? html`
          <span class="text-[10px] px-1.5 py-0.5 rounded-full shrink-0 bg-amber-500/20 text-amber-400 animate-pulse">Running</span>
        ` : ""}

        <div class="flex-1"></div>

        <!-- Model selector -->
        <div class="relative shrink-0">
          <button
            id="model-trigger"
            class="flex items-center gap-1 px-2 py-1 text-xs rounded border border-border hover:bg-accent transition-colors"
            @click=${toggleModelDropdown}
          >
            <span class="max-w-[120px] sm:max-w-[200px] truncate">${currentModel?.id || "No model"}</span>
            ${icon(ChevronDown, "xs")}
          </button>
          ${showModelDropdown ? (() => {
            const sorted = [...availableModels].sort((a, b) => a.id.localeCompare(b.id));
            const filtered = modelFilter
              ? sorted.filter((m) => m.id.toLowerCase().includes(modelFilter.toLowerCase()))
              : sorted;
            return html`
            <div
              id="model-dropdown"
              class="fixed right-4 mt-1 z-[200] w-64 sm:w-72 max-h-96 flex flex-col rounded-md border border-border bg-popover shadow-lg"
            >
              <div class="p-1.5 border-b border-border shrink-0">
                <input
                  id="model-filter"
                  type="text"
                  placeholder="Filter models..."
                  class="w-full px-2 py-1 text-xs rounded border border-border bg-background text-foreground outline-none"
                  .value=${modelFilter}
                  @input=${(e: Event) => { modelFilter = (e.target as HTMLInputElement).value; renderApp(); requestAnimationFrame(() => document.getElementById("model-filter")?.focus()); }}
                  @keydown=${(e: KeyboardEvent) => { if (e.key === "Escape") { showModelDropdown = false; renderApp(); }}}
                />
              </div>
              <div class="overflow-y-auto flex-1">
                ${filtered.map(
                  (m) => html`
                    <button
                      class="w-full text-left px-3 py-2 text-xs hover:bg-accent transition-colors ${m.id === currentModel?.id ? 'bg-accent/50' : ''}"
                      @click=${() => handleModelSelect(m)}
                    >
                      ${m.id}
                    </button>
                  `
                )}
                ${filtered.length === 0 ? html`<div class="px-3 py-2 text-xs text-muted-foreground">No matches</div>` : ""}
              </div>
            </div>
          `; })() : ""}
        </div>

        <!-- Thinking level -->
        <select
          class="text-xs px-1.5 py-1 rounded border border-border bg-background shrink-0"
          .value=${thinkingLevel}
          @change=${(e: Event) => handleThinkingChange((e.target as HTMLSelectElement).value)}
        >
          <option value="off">No thinking</option>
          <option value="minimal">Minimal</option>
          <option value="low">Low</option>
          <option value="medium">Medium</option>
          <option value="high">High</option>
        </select>

        ${toolNames.length > 0 ? html`
          <span class="text-[10px] text-muted-foreground shrink-0 hidden sm:inline" title=${toolNames.join(", ")}>
            ${toolNames.length} tools
          </span>
        ` : ""}

        ${contextPanel.renderContextMeter()}

        <button
          class="p-1.5 rounded hover:bg-accent transition-colors shrink-0"
          title="Context insights (all sessions)"
          @click=${insightsPanel.toggleInsights}
        >
          ${insightsPanel.isInsightsOpen() ? icon(PanelLeftClose, "sm") : icon(BarChart3, "sm")}
        </button>

        <button
          class="p-1.5 rounded hover:bg-accent transition-colors shrink-0"
          title="Code debugging (files / git)"
          @click=${debug.toggleDebug}
        >
          ${debug.isDebugOpen() ? icon(PanelLeftClose, "sm") : icon(Code2, "sm")}
        </button>

        <button
          class="p-1.5 rounded hover:bg-accent transition-colors shrink-0"
          title="Session history (tree / fork)"
          @click=${treePanel.toggleHistory}
        >
          ${treePanel.isHistoryOpen() ? icon(PanelLeftClose, "sm") : icon(History, "sm")}
        </button>

        <button
          class="p-1.5 rounded hover:bg-accent transition-colors shrink-0"
          title="Settings"
          @click=${settingsPanel.toggleSettings}
        >
          ${settingsPanel.isSettingsOpen() ? icon(PanelLeftClose, "sm") : icon(Settings, "sm")}
        </button>

        <theme-toggle class="shrink-0" @click=${syncThemeToggle}></theme-toggle>
      </div>

      <!-- Notice banner -->
      ${notice ? html`
        <div class="px-4 py-2 text-sm border-b bg-green-500/10 text-green-400 border-green-500/20">
          ${notice}
        </div>
      ` : ""}

      <!-- Error banner 已移进对话流（带 Retry），见 messages-scroll 内 -->

      <!-- Messages area -->
      <div class="flex-1 overflow-y-auto px-3 sm:px-4 py-4" id="messages-scroll">
        ${messages.length === 0 && !isStreaming && !errorMessage ? html`
          <div class="flex items-center justify-center h-full text-muted-foreground text-sm">
            Send a message to start a conversation
          </div>
        ` : html`
          <div class="max-w-4xl mx-auto flex flex-col gap-3">
            <message-list
              .messages=${visibleMessages()}
              .tools=${[]}
              .pendingToolCalls=${new Set()}
              .isStreaming=${isStreaming}
            ></message-list>

            <!-- 流式容器**常挂**、可见性由组件自理：没有消息时它渲染空内容，那个 2×4 光标
                 已被 app.css 全局藏掉。⚠️ 此前是把它包进一个按状态加/摘 hidden 类的外层
                 div —— 那层的类只在 renderApp() 时更新，而流式期间的增量并不触发 renderApp，
                 于是「agent_start 到第一次 ≥200ms 静默之间」整段文字被 display:none 藏着
                 （连续快流时肉眼就是「文字不流、到暂停才蹦出来」）；去掉那层即根除。 -->
            <streaming-message-container
              .tools=${[]}
              .isStreaming=${isStreaming}
              .pendingToolCalls=${new Set()}
              .toolResultsById=${toolResultsById}
            ></streaming-message-container>

            ${waiting ? html`
              <div class="typing-dots mx-4 mb-3" role="status" aria-label="Assistant is working">
                <span></span><span></span><span></span>
              </div>
            ` : ""}

            <!-- 错误块（对话流内，带重试）—— 原先在顶部横幅、5 秒自动消失 -->
            ${errorMessage ? html`
              <div class="mx-4 mb-3 px-3 py-2 rounded-md flex items-center gap-3 text-sm bg-destructive/10 text-destructive border border-destructive/20">
                <span class="flex-1 min-w-0 break-words">${errorMessage}</span>
                ${lastPromptText ? html`
                  <button
                    class="px-2 py-1 text-xs rounded border border-destructive/30 hover:bg-destructive/10 transition-colors shrink-0"
                    @click=${handleRetry}
                  >Retry</button>
                ` : ""}
              </div>
            ` : ""}
          </div>
        `}
      </div>

      <!-- Input area -->
      <div class="border-t border-border px-3 sm:px-4 py-2 sm:py-3 shrink-0">
        <div class="max-w-4xl mx-auto">
          <message-editor
            .isStreaming=${isStreaming}
            .currentModel=${currentModel ? { provider: currentModel.provider, id: currentModel.id, name: currentModel.name } as any : undefined}
            .thinkingLevel=${thinkingLevel}
            .showAttachmentButton=${false}
            .showModelSelector=${false}
            .showThinkingSelector=${false}
            .onSend=${(input: string) => handleSend(input)}
            .onAbort=${() => handleAbort()}
          ></message-editor>
          <div class="flex items-center gap-2 mt-1.5">
            <button
              class="flex items-center gap-1 px-2 py-1 text-xs rounded border border-border hover:bg-accent transition-colors text-muted-foreground shrink-0"
              @click=${handleFollowUp}
              ?disabled=${isStreaming}
              title="Continue / follow up from the last user turn"
            >${icon(Send, "xs")} Continue</button>
            <button
              class="flex items-center gap-1 px-2 py-1 text-xs rounded border border-border hover:bg-accent transition-colors text-muted-foreground shrink-0"
              @click=${handleSteer}
              ?disabled=${isStreaming}
              title="Steer the current turn"
            >${icon(Compass, "xs")} Steer</button>
            <span class="text-[10px] text-muted-foreground hidden sm:inline">Ctrl+Enter to continue</span>
          </div>
        </div>
      </div>
    </div>

    ${debug.renderDebugPanel()}

    ${treePanel.renderHistoryPanel()}

    ${statsPanel.renderStatsModal()}

    ${contextPanel.renderContextPanel()}

    ${insightsPanel.renderInsightsPanel()}

    ${settingsPanel.renderSettingsPanel()}
    ${workspacesPanel.renderBrowser()}
  `;

  render(appHtml, app);

  if (isStreaming) {
    const scrollEl = document.getElementById("messages-scroll");
    if (scrollEl) {
      const isNearBottom = scrollEl.scrollHeight - scrollEl.scrollTop - scrollEl.clientHeight < 150;
      if (isNearBottom) {
        scrollEl.scrollTop = scrollEl.scrollHeight;
      }
    }
  }
}

// ── Init ──

initRuntime(send, renderApp);
renderApp();
connectWs();
