package com.pijava.web;

import java.nio.file.Path;

import com.pijava.coding.agent.cli.Args;
import com.pijava.coding.agent.core.AgentSession;
import com.pijava.web.WebProtocol.WebServerMessage;
import com.pijava.web.WorkspaceProtocol.WorkspaceEntry;

/** 工作区会话服务：登记命令处理 + 按 cwd 重建会话并广播（web 独有面）。 */
final class WorkspaceSessionService {

    private final Args args;
    private final WebSessionState state;
    private final java.util.function.Consumer<WebServerMessage> send;

    WorkspaceSessionService(Args args, WebSessionState state,
                            java.util.function.Consumer<WebServerMessage> send) {
        this.args = args;
        this.state = state;
        this.send = send;
    }

    /** 处理一条工作区命令（list/add/rename/remove/switch）。 */
    void handle(WebProtocol.WebClientMessage.WorkspaceCommand command) {
        try {
            switch (command.action() == null ? "list" : command.action()) {
                case "list" -> publishList();
                case "add" -> {
                    state.workspaces.add(command.path(), command.title());
                    publishList();
                }
                case "rename" -> {
                    state.workspaces.rename(command.id(), command.title());
                    publishList();
                }
                case "remove" -> {
                    if (command.id().equals(state.workspaces.defaultId())) {
                        send.accept(new WebServerMessage.Error("Cannot remove the default workspace"));
                        return;
                    }
                    state.workspaces.remove(command.id());
                    if (command.id().equals(state.currentWorkspaceId())) {
                        state.currentWorkspaceId(null);
                    }
                    publishList();
                }
                case "switch" -> switchTo(command.id());
                default -> send.accept(new WebServerMessage.Error(
                    "Unknown workspace action: " + command.action()));
            }
        } catch (IllegalArgumentException e) {
            send.accept(new WebServerMessage.Error(e.getMessage()));
        }
    }

    private void publishList() {
        send.accept(new WebServerMessage.WorkspaceList(
            state.workspaces.list(), state.currentWorkspaceId(),
            state.workspaces.defaultId()));
    }

    /** 切换工作区：按登记 cwd 重建会话，经共享 state 广播给所有客户端。 */
    private void switchTo(String id) {
        WorkspaceEntry entry = state.workspaces.find(id);
        if (entry == null) {
            send.accept(new WebServerMessage.Error("Workspace not found: " + id));
            return;
        }
        var previous = state.session();
        var next = AgentSession.createWeb(args, entry.path());
        try {
            previous.closeForReplacement("workspace", next.sessionId());
        } catch (Exception ignored) {
            // 忽略旧会话关闭失败（与 newSession 同）
        }
        state.currentWorkspaceId(id);
        state.swap(next);
        publishList();
    }

    /**
     * 目录选择浏览：从文件系统列目录（仅目录项）。path 空 = 列出可用根。
     * 与文件浏览器不同，此处不限制在工作区内——用户要能选任意目录作工作区。
     */
    void browseDir(String path) {
        try {
            java.nio.file.Path dir = (path == null || path.isBlank())
                ? null : java.nio.file.Path.of(path).toAbsolutePath().normalize();
            var entries = new java.util.ArrayList<WebProtocolDto.DirEntry>();
            if (dir == null) {
                // 空路径：列文件系统根（Windows 各盘符 / Unix 的 /）。
                for (var root : java.io.File.listRoots()) {
                    entries.add(new WebProtocolDto.DirEntry(
                        root.getPath(), "dir", 0L, 0L));
                }
                send.accept(new WebServerMessage.DirListing("", entries));
                return;
            }
            if (!java.nio.file.Files.isDirectory(dir)) {
                dir = dir.getParent();
            }
            if (dir == null || !java.nio.file.Files.isDirectory(dir)) {
                send.accept(new WebServerMessage.Error("Directory not found: " + path));
                return;
            }
            try (var stream = java.nio.file.Files.list(dir)) {
                stream.filter(java.nio.file.Files::isDirectory)
                    .sorted(java.util.Comparator.comparing(p -> p.getFileName().toString().toLowerCase()))
                    .forEach(p -> entries.add(new WebProtocolDto.DirEntry(
                        p.getFileName().toString(), "dir", 0L, 0L)));
            }
            send.accept(new WebServerMessage.DirListing(dir.toString(), entries));
        } catch (Exception e) {
            send.accept(new WebServerMessage.Error(
                "Cannot list directory: " + (e.getMessage() == null ? e : e.getMessage())));
        }
    }

    /** 当前工作区 cwd（无则进程 user.dir）。 */
    Path cwd() {
        var id = state.currentWorkspaceId();
        var entry = id == null ? null : state.workspaces.find(id);
        return entry == null ? Path.of(System.getProperty("user.dir")) : Path.of(entry.path());
    }
}
