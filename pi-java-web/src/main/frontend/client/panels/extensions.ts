// 扩展清单数据源（仅在设置弹窗「Extensions」分类展示，无独立面板）。
import { html, nothing } from "lit";

import type { ExtensionInfo } from "../../shared/protocol.js";
import { send, requestRender } from "../runtime.js";

let loading = false;
let rows: ExtensionInfo[] | null = null;

/** 会话换实例（new/fork/load）后清单会变：标记失效，下次打开设置时重新拉。 */
export function onSessionChanged(): void {
  rows = null;
  loading = false;
}

/** 处理 extensions 服务端消息。 */
export function onExtensions(extensions: ExtensionInfo[]): void {
  rows = extensions;
  loading = false;
  requestRender();
}

/** 扩展列表内容（供设置弹窗渲染）。 */
export function renderExtensionList() {
  if (loading && !rows) return html`<div class="debug-empty">Loading extensions...</div>`;
  if (!rows) return html`<div class="debug-empty">No extension data</div>`;
  if (rows.length === 0) return html`<div class="debug-empty">
    No extensions loaded. Add one with <code>-e &lt;path&gt;</code>, keep a JAR on
    the classpath, or run <code>pi-java install &lt;source&gt;</code>.
  </div>`;
  const loaded = rows.filter((e) => e.loaded).length;
  return html`
    <div class="history-hint">${loaded} loaded / ${rows.length} installed</div>
    ${rows.map(renderRow)}
  `;
}

/** 确保扩展数据已拉取（设置弹窗打开时调用）。 */
export function ensureExtensions(): void {
  if (rows === null && !loading) {
    loading = true;
    send({ type: "getExtensions" });
  }
}

function renderRow(e: ExtensionInfo) {
  return html`
    <div class="ext-row ${e.loaded ? "" : "ext-row-idle"}">
      <div class="ext-row-head">
        <span class="ext-name">${e.name}</span>
        ${e.version ? html`<span class="ext-badge">v${e.version}</span>` : nothing}
        ${e.builtin ? html`<span class="ext-badge ext-badge-builtin">builtin</span>` : nothing}
        ${e.scope ? html`<span class="ext-badge">${e.scope}</span>` : nothing}
        ${e.source ? html`<span class="ext-badge">${e.source}</span>` : nothing}
        ${e.loaded ? nothing : html`<span class="ext-badge ext-badge-idle">not loaded</span>`}
      </div>
      ${e.description ? html`<div class="ext-desc">${e.description}</div>` : nothing}
      <div class="ext-path mono" title=${e.path}>${e.path || "—"}</div>
      ${renderChips(e)}
    </div>
  `;
}

function renderChips(e: ExtensionInfo) {
  const groups = [
    { label: "tools", items: e.tools },
    { label: "commands", items: e.commands },
    { label: "providers", items: e.providers },
    { label: "skills", items: e.skills },
  ].filter((g) => g.items && g.items.length > 0);
  if (groups.length === 0) return nothing;
  return html`
    <div class="ext-chips">
      ${groups.map(
        (g) => html`<span class="ext-chip" title=${g.items.join(", ")}>${g.label} ${g.items.length}</span>`,
      )}
    </div>
  `;
}
