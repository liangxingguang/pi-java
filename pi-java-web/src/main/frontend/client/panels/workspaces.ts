// 工作区侧栏（web 独有面，dsh 形态）：登记本地目录，切换决定会话 cwd。
import { html, nothing } from "lit";
import { icon } from "@mariozechner/mini-lit";
import { FolderOpen, Plus, Pencil, Trash2, Folder } from "lucide";

import type { WorkspaceEntry, DirEntry } from "../../shared/protocol.js";
import { send, requestRender } from "../runtime.js";

let workspaces: WorkspaceEntry[] = [];
let currentId: string | null = null;
let defaultId: string | null = null;
let adding = false;
let editingId: string | null = null;
let draftPath = "";
let draftTitle = "";
// 目录选择弹窗状态
let browsing = false;
let browsePath = "";
let browseEntries: DirEntry[] | null = null;

export function onWorkspaceList(msg: {
  workspaces: WorkspaceEntry[];
  currentWorkspaceId?: string;
  defaultWorkspaceId?: string;
}): void {
  workspaces = msg.workspaces || [];
  currentId = msg.currentWorkspaceId || null;
  defaultId = msg.defaultWorkspaceId || null;
  requestRender();
}

/** 目录浏览结果（browseDir 回包）。 */
export function onDirListing(path: string, entries: DirEntry[]): void {
  if (!browsing) return;
  browsePath = path;
  browseEntries = entries;
  requestRender();
}

/** 当前工作区名（无登记 = 启动目录，显示 Default）。 */
function currentName(): string {
  const current = workspaces.find((w) => w.id === currentId);
  return current ? current.title : "Default workspace";
}

function hasCurrentWorkspace(): boolean {
  return currentId !== null && workspaces.some((w) => w.id === currentId);
}

export function refreshWorkspaces(): void {
  send({ type: "workspaceCommand", action: "list" });
}

function command(action: string, extra: Record<string, string> = {}): void {
  send({ type: "workspaceCommand", action, ...extra });
}

function startAdd(): void {
  adding = true;
  editingId = null;
  draftPath = "";
  draftTitle = "";
  requestRender();
}

function startEdit(entry: WorkspaceEntry): void {
  editingId = entry.id;
  adding = false;
  draftTitle = entry.title;
  requestRender();
}

function commitDraft(): void {
  if (adding && draftPath.trim()) {
    command("add", { path: draftPath.trim(), title: draftTitle.trim() });
  } else if (editingId && draftTitle.trim()) {
    command("rename", { id: editingId, title: draftTitle.trim() });
  }
  adding = false;
  editingId = null;
  draftPath = "";
  draftTitle = "";
}

function cancelDraft(): void {
  adding = false;
  editingId = null;
  requestRender();
}

function openBrowser(): void {
  browsing = true;
  browsePath = "";
  browseEntries = null;
  send({ type: "browseDir", path: "" });
  requestRender();
}

function closeBrowser(): void {
  browsing = false;
  requestRender();
}

function browseInto(entry: DirEntry): void {
  const child = browsePath ? `${browsePath.replace(/[\\/]$/, "")}/${entry.name}` : entry.name;
  send({ type: "browseDir", path: child });
  requestRender();
}

/** 上一级目录；已在盘符根/文件系统根时回到根列表（空路径）。 */
function parentPath(path: string): string {
  if (!path) return "";
  const trimmed = path.replace(/[\\/]+$/, "");
  if (!trimmed || /^[A-Za-z]:$/.test(trimmed)) return "";
  const slash = Math.max(trimmed.lastIndexOf("/"), trimmed.lastIndexOf("\\"));
  if (slash < 0) return "";
  if (slash === 0) return trimmed.startsWith("/") ? "/" : "";
  const parent = trimmed.slice(0, slash);
  return /^[A-Za-z]:$/.test(parent) ? `${parent}\\` : parent;
}

function browseUp(): void {
  const parent = parentPath(browsePath);
  browsePath = parent;
  browseEntries = null;
  send({ type: "browseDir", path: parent });
  requestRender();
}

function selectBrowsed(): void {
  if (browsePath) {
    draftPath = browsePath;
  }
  closeBrowser();
  requestRender();
}

/** 目录选择弹窗（挂到应用根节点，避免被侧栏 transform 变成定位包含块）。 */
export function renderBrowser() {
  if (!browsing) return nothing;
  return html`
    <div class="history-overlay open" @click=${closeBrowser}></div>
    <div class="stats-panel open" style="width:520px" role="dialog" aria-label="Select directory">
      <div class="history-header">
        <span style="font-size:13px;font-weight:600">Select directory</span>
        <button class="history-header-btn" @click=${closeBrowser} title="Close">${icon(FolderOpen, "sm")}</button>
      </div>
      <div style="display:flex;align-items:center;gap:8px;padding:8px 12px;font-size:12px;color:var(--muted-foreground)">
        <button class="text-xs px-2 py-1 rounded border border-border" @click=${browseUp}
                .disabled=${!browsePath}>↑ Up</button>
        <span style="word-break:break-all">${browsePath || "File system roots"}</span>
      </div>
      <div class="stats-body ext-body" style="min-height:240px;max-height:360px;overflow-y:auto">
        ${browseEntries === null ? html`<div class="debug-empty">Loading...</div>`
          : browseEntries.length === 0 ? html`<div class="debug-empty">No subdirectories</div>`
          : browseEntries.map((e) => html`
            <button class="history-node" style="width:100%;text-align:left"
                    @click=${() => browseInto(e)}>
              ${icon(Folder, "xs")}<span class="truncate">${e.name}</span>
            </button>
          `)}
      </div>
      <div style="display:flex;justify-content:flex-end;gap:6px;padding:10px 12px;border-top:1px solid var(--border)">
        <button class="text-xs px-2 py-1 rounded border border-border" @click=${closeBrowser}>Cancel</button>
        <button class="text-xs px-2 py-1 rounded border border-border" @click=${selectBrowsed}
                .disabled=${!browsePath}>Select current</button>
      </div>
    </div>
  `;
}

/** 侧栏工作区区块（渲染在 Sessions 标题之上）。 */
export function renderWorkspaces() {
  return html`
    <div style="padding:12px 14px;border-bottom:1px solid var(--border);flex-shrink:0">
      <div style="display:flex;align-items:center;justify-content:space-between;margin-bottom:8px">
        <span style="font-size:12px;font-weight:600;color:var(--muted-foreground)" title="Current workspace">
          ${currentName()}
        </span>
        <button
          style="padding:4px;border-radius:6px;border:none;background:transparent;cursor:pointer;color:var(--foreground);display:flex"
          title="Add workspace"
          @click=${startAdd}
        >${icon(Plus, "xs")}</button>
      </div>
      ${workspaces.length > 0 && !hasCurrentWorkspace() ? html`
        <div style="font-size:11px;color:var(--muted-foreground);margin-bottom:6px">
          Click a workspace below to switch.
        </div>
      ` : nothing}
      ${(adding || editingId) ? html`
        <div style="display:flex;flex-direction:column;gap:4px;margin-bottom:8px">
          ${adding ? html`
            <div style="display:flex;gap:4px">
              <input type="text" placeholder="Directory path" class="w-full px-2 py-1 text-xs rounded border border-border bg-background text-foreground outline-none"
                .value=${draftPath} @input=${(e: Event) => { draftPath = (e.target as HTMLInputElement).value; }} />
              <button class="text-xs px-2 py-1 rounded border border-border" title="Browse directories"
                      @click=${openBrowser}>…</button>
            </div>
          ` : nothing}
          <input type="text" placeholder="Display name" class="w-full px-2 py-1 text-xs rounded border border-border bg-background text-foreground outline-none"
            .value=${draftTitle} @input=${(e: Event) => { draftTitle = (e.target as HTMLInputElement).value; }} />
          <div style="display:flex;gap:4px">
            <button class="text-xs px-2 py-1 rounded border border-border" @click=${commitDraft}>Save</button>
            <button class="text-xs px-2 py-1 rounded border border-border" @click=${cancelDraft}>Cancel</button>
          </div>
        </div>
      ` : nothing}
      <div style="display:flex;flex-direction:column;gap:2px">
        ${workspaces.map((w) => html`
          <div style="display:flex;align-items:center;gap:4px;padding:4px 6px;border-radius:6px;
                      background:${w.id === currentId ? 'var(--accent)' : 'transparent'};cursor:pointer"
               title="Click to switch workspace"
               @click=${() => command("switch", { id: w.id })}>
            ${icon(FolderOpen, "xs")}
            <span class="truncate flex-1" style="font-size:12px" title=${w.path}>${w.title}</span>
            <button class="text-xs px-2 py-1 rounded border border-border"
                    title="Switch to this workspace"
                    @click=${(e: Event) => { e.stopPropagation(); command("switch", { id: w.id }); }}>
              Switch
            </button>
            <button style="border:none;background:transparent;cursor:pointer;padding:2px;color:var(--muted-foreground)"
                    title="Rename" @click=${(e: Event) => { e.stopPropagation(); startEdit(w); }}>
              ${icon(Pencil, "xs")}
            </button>
            ${w.id === defaultId ? nothing : html`
              <button style="border:none;background:transparent;cursor:pointer;padding:2px;color:var(--muted-foreground)"
                      title="Remove" @click=${(e: Event) => { e.stopPropagation(); command("remove", { id: w.id }); }}>
                ${icon(Trash2, "xs")}
              </button>
            `}
          </div>
        `)}
      </div>
    </div>
  `;
}
