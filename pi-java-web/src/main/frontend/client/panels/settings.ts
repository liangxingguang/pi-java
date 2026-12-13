// 设置弹窗（web 独有面，参考 dsh）：模态 + 左侧分类导航 + 右侧内容区。
import { html, nothing } from "lit";
import { icon } from "@mariozechner/mini-lit";
import { X, Settings2, Cpu, Puzzle } from "lucide";

import { send, requestRender } from "../runtime.js";
import * as extensionsPanel from "./extensions.js";

type Section = "general" | "model" | "extensions";

const SECTIONS: { id: Section; label: string; icon: unknown }[] = [
  { id: "general", label: "General", icon: Settings2 },
  { id: "model", label: "Model", icon: Cpu },
  { id: "extensions", label: "Extensions", icon: Puzzle },
];

const SETTING_DEFS: { key: string; label: string; options: string[] }[] = [
  { key: "theme", label: "Theme", options: ["dark", "light"] },
  { key: "defaultThinkingLevel", label: "Default thinking", options: ["off", "minimal", "low", "medium", "high", "xhigh"] },
  { key: "steeringMode", label: "Steering mode", options: ["one-at-a-time", "all"] },
  { key: "followUpMode", label: "Follow-up mode", options: ["one-at-a-time", "all"] },
  { key: "defaultProjectTrust", label: "Project trust", options: ["prompt", "yes", "never"] },
  { key: "hideThinkingBlock", label: "Hide thinking block", options: ["false", "true"] },
];

const TEXT_SETTING_DEFS: { key: string; label: string; type: "text" | "password"; placeholder: string }[] = [
  { key: "defaultBaseUrl", label: "API base URL", type: "text", placeholder: "https://api.example.com/v1" },
  { key: "defaultApiKey", label: "API key", type: "password", placeholder: "blank = env / auth.json" },
];

let settingsOpen = false;
let settingsState: Record<string, string> | undefined;
let modelDraft: Record<string, string> | undefined;
let modelDirty = false;
let section: Section = "general";

export function isSettingsOpen(): boolean {
  return settingsOpen;
}

export function toggleSettings() {
  if (!settingsOpen) {
    settingsState = undefined;
    modelDraft = undefined;
    modelDirty = false;
    section = "general";
    send({ type: "getSettings" });
    extensionsPanel.ensureExtensions();
  }
  settingsOpen = !settingsOpen;
  requestRender();
}

function setSetting(key: string, value: string) {
  settingsState = { ...(settingsState || {}), [key]: value };
  send({ type: "setSetting", key, value });
  requestRender();
}

function modelValues(): Record<string, string> {
  if (!modelDraft) {
    modelDraft = Object.fromEntries(
      TEXT_SETTING_DEFS.map((d) => [d.key, settingsState?.[d.key] ?? ""]));
  }
  return modelDraft;
}

function modelHasChanges(): boolean {
  if (!modelDraft) return false;
  return TEXT_SETTING_DEFS.some((d) =>
    (modelDraft![d.key] ?? "") !== (settingsState?.[d.key] ?? ""));
}

function updateModelDraft(key: string, value: string) {
  modelDraft = { ...modelValues(), [key]: value };
  modelDirty = true;
  requestRender();
}

function applyModelSettings() {
  if (!settingsState || !modelDraft) return;
  for (const d of TEXT_SETTING_DEFS) {
    const next = modelDraft[d.key] ?? "";
    if (next !== (settingsState[d.key] ?? "")) {
      send({ type: "setSetting", key: d.key, value: next });
    }
  }
  modelDirty = false;
  requestRender();
}

/** 处理 settingsState 服务端消息。 */
export function onSettingsState(settings: Record<string, string>): void {
  settingsState = settings;
  if (!modelDirty) {
    modelDraft = Object.fromEntries(
      TEXT_SETTING_DEFS.map((d) => [d.key, settings[d.key] ?? ""]));
  }
  requestRender();
}

function renderGeneral() {
  if (!settingsState) return html`<div class="debug-empty">Loading...</div>`;
  return html`
    <div class="settings-section-title">General</div>
    ${SETTING_DEFS.map((d) => html`
      <div class="setting-row">
        <label>${d.label}</label>
        <select class="setting-select" .value=${settingsState?.[d.key] ?? ""}
          @change=${(e: Event) => setSetting(d.key, (e.target as HTMLSelectElement).value)}>
          ${d.options.map((o) => html`<option value=${o}>${o}</option>`)}
        </select>
      </div>
    `)}
    <div class="history-hint">Settings persist globally and apply immediately where supported.</div>
  `;
}

function renderModel() {
  if (!settingsState) return html`<div class="debug-empty">Loading...</div>`;
  const draft = modelValues();
  const changed = modelHasChanges();
  return html`
    <div class="settings-section-title">API access</div>
    ${TEXT_SETTING_DEFS.map((d) => html`
      <div class="setting-row">
        <label>${d.label}</label>
        <input class="setting-input" type=${d.type} placeholder=${d.placeholder}
          .value=${draft[d.key] ?? ""}
          @input=${(e: Event) => updateModelDraft(d.key, (e.target as HTMLInputElement).value)} />
      </div>
    `)}
    <button class="settings-apply-btn" @click=${applyModelSettings} ?disabled=${!changed}>Apply</button>
    <div class="history-hint">Click Apply to save API base URL/key; they take effect on the next request. models.json providers keep their own baseUrl. Current model and thinking level are controlled from the top bar.</div>
  `;
}

function renderContent() {
  switch (section) {
    case "general": return renderGeneral();
    case "model": return renderModel();
    case "extensions": return html`
      <div class="settings-section-title">Extensions</div>
      ${extensionsPanel.renderExtensionList()}
    `;
  }
}

export function renderSettingsPanel() {
  if (!settingsOpen) return nothing;
  return html`
    <div class="history-overlay open" @click=${toggleSettings}></div>
    <div class="settings-modal" role="dialog" aria-label="Settings">
      <div class="settings-topbar">
        <span style="font-size:14px;font-weight:600">Settings</span>
        <button class="history-header-btn" @click=${toggleSettings} title="Close">${icon(X, "sm")}</button>
      </div>
      <div class="settings-body">
        <nav class="settings-nav">
          ${SECTIONS.map((s) => html`
            <button class="settings-nav-item ${s.id === section ? "active" : ""}"
              @click=${() => { section = s.id; requestRender(); }}>
              ${icon(s.icon as never, "sm")}<span>${s.label}</span>
            </button>
          `)}
        </nav>
        <div class="settings-content">${renderContent()}</div>
      </div>
    </div>
  `;
}
