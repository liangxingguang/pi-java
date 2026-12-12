package com.pijava.web;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.databind.node.ObjectNode;

/**
 * WebSocket 线格式 DTO（从 {@link WebProtocol} 拆出，守住 500 行上限）。
 * 引用处用 {@code WebProtocolDto.Xxx}；语义与 pi-webui {@code shared/protocol.ts} 对齐。
 */
public final class WebProtocolDto {

    private WebProtocolDto() {}

    /** 模型信息（pi-webui {@code ModelInfo}）。 */
    public record ModelInfo(String provider, String id, String name) {}

    /** 会话列表项（pi-webui {@code SessionListItem}）。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SessionListItem(
            String id, String path, String name, String cwd,
            String created, String modified, int messageCount, String firstMessage,
            String workspaceId, String workspaceTitle, String workspacePath) {}

    /** 序列化 agent 状态（pi-webui {@code SerializedAgentState}）。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SerializedAgentState(
            List<ObjectNode> messages, ModelInfo model, String thinkingLevel,
            String systemPrompt, boolean isStreaming, ObjectNode streamingMessage,
            String errorMessage, List<String> tools, String sessionId, String sessionName) {}

    /** 目录项（文件浏览器）。 */
    public record DirEntry(String name, String kind, long size, long modifiedMs) {}

    /** git status 项（{@code indexStatus}/{@code workTreeStatus}：A/M/D/R/C/U，空 = 无）。 */
    public record StatusEntry(String path, String indexStatus, String workTreeStatus) {}

    /** git 提交项。 */
    public record CommitInfo(String id, String message, String author, String date) {}

    /** skill 项（Stage C）。 */
    public record SkillInfo(String name, String description) {}

    /** 扩展面板项（web 独有面）——{@link WebExtensions} 合成「已加载 + 已安装」视图。
     * 字段：name/path/source/scope/origin/builtin/loaded/version/description/tools/
     * commands/providers/skills；详意见 docs/map/05。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ExtensionInfo(
            String name, String path, String source, String scope, String origin,
            boolean builtin, boolean loaded, String version, String description,
            List<String> tools, List<String> commands, List<String> providers,
            List<String> skills) {}
}
