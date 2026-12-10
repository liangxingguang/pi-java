// 工作区侧栏（web 独有面，dsh 形态）：登记本地目录，切换决定会话 cwd。
import { html, nothing } from "lit";
import { icon } from "@mariozechner/mini-lit";
import { FolderOpen, Plus, Pencil, Trash2 } from "lucide";

import type { WorkspaceEntry } from "../../shared/protocol.js";
import { send, requestRender } from "../runtime.js";

let workspaces: WorkspaceEntry[] = [];
let currentId: string | null = null;
let adding = false;
let editingId: string | null = null;
let draftPath = "";
let draftTitle = "";

export function onWorkspaceList(msg: { workspaces: WorkspaceEntry[]; currentWorkspaceId?: string }): void {
  workspaces = msg.workspaces || [];
  currentId = msg.currentWorkspaceId || null;
  requestRender();
}

/** 当前工作区名（无登记 = 启动目录，显示 Default）。 */
function currentName(): string {
  const current = workspaces.find((w) => w.id === currentId);
  return current ? current.title : "Default workspace";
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
      ${(adding || editingId) ? html`
        <div style="display:flex;flex-direction:column;gap:4px;margin-bottom:8px">
          ${adding ? html`
            <input type="text" placeholder="Directory path" class="w-full px-2 py-1 text-xs rounded border border-border bg-background text-foreground outline-none"
              .value=${draftPath} @input=${(e: Event) => { draftPath = (e.target as HTMLInputElement).value; }} />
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
               @click=${() => command("switch", { id: w.id })}>
            ${icon(FolderOpen, "xs")}
            <span class="truncate flex-1" style="font-size:12px" title=${w.path}>${w.title}</span>
            <button style="border:none;background:transparent;cursor:pointer;padding:2px;color:var(--muted-foreground)"
                    title="Rename" @click=${(e: Event) => { e.stopPropagation(); startEdit(w); }}>
              ${icon(Pencil, "xs")}
            </button>
            <button style="border:none;background:transparent;cursor:pointer;padding:2px;color:var(--muted-foreground)"
                    title="Remove" @click=${(e: Event) => { e.stopPropagation(); command("remove", { id: w.id }); }}>
              ${icon(Trash2, "xs")}
            </button>
          </div>
        `)}
      </div>
    </div>
  `;
}
