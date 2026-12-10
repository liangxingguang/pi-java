package com.pijava.web;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import com.pijava.web.WorkspaceProtocol.WorkspaceEntry;

/**
 * 工作区登记（web 独有面，dsh 形态）：本地目录的持久化登记，非会话本身。
 *
 * <p>目录路径经 realpath 规范化；登记 id 稳定，重命名只改 title。删除登记
 * 不碰磁盘目录与会话（对齐 dsh——删的是登记，不是数据）。</p>
 */
final class WorkspaceRegistry {

    /** 登记文件：与 gateway-token 同目录。 */
    static final Path DEFAULT_FILE = Path.of(
        System.getProperty("user.home"), ".pi-java", "web", "workspaces.json");

    /** 默认工作区显示名（对齐 dsh：目录末段名，非 "Default"）。 */
    static final String DEFAULT_TITLE = "default-workspace";

    private final Path file;
    private final ObjectMapper mapper = new ObjectMapper();
    private List<WorkspaceEntry> entries = new ArrayList<>();
    private String defaultWorkspaceId;

    WorkspaceRegistry() {
        this(DEFAULT_FILE);
    }

    WorkspaceRegistry(Path file) {
        this.file = file;
        load();
    }

    /** 当前登记（副本）。 */
    synchronized List<WorkspaceEntry> list() {
        return List.copyOf(entries);
    }

    /** 默认工作区 id（删除后保留，不重建——对齐 dsh）。 */
    synchronized String defaultId() {
        return defaultWorkspaceId;
    }

    /**
     * 首次使用（无登记且无默认 id）时把给定目录登记为默认工作区。
     * 路径取进程启动目录——与 pi-java 既有 cwd 语义一致，不改变现有行为。
     */
    synchronized WorkspaceEntry ensureDefault(String cwd) {
        if (defaultWorkspaceId != null || !entries.isEmpty()) {
            return null;
        }
        var entry = add(cwd, DEFAULT_TITLE);
        defaultWorkspaceId = entry.id();
        persist();
        return entry;
    }

    /** 按 id 找登记。 */
    synchronized WorkspaceEntry find(String id) {
        if (id == null) {
            return null;
        }
        return entries.stream().filter(e -> e.id().equals(id)).findFirst().orElse(null);
    }

    /**
     * 登记一个目录；已登记（同 realpath）则幂等返回既有项。
     *
     * @param path 目录路径（必须存在且是目录）
     * @param title 显示名（空则取目录名）
     * @return 登记项
     * @throws IllegalArgumentException 路径无效
     */
    synchronized WorkspaceEntry add(String path, String title) {
        var dir = resolveDir(path);
        var key = normalize(dir);
        var existing = entries.stream().filter(e -> normalize(Path.of(e.path())).equals(key))
            .findFirst().orElse(null);
        if (existing != null) {
            return existing;
        }
        var entry = new WorkspaceEntry(UUID.randomUUID().toString(), dir.toString(),
            title == null || title.isBlank() ? dir.getFileName().toString() : title);
        entries.add(entry);
        persist();
        return entry;
    }

    /** 改名；id 不存在返回 null。 */
    synchronized WorkspaceEntry rename(String id, String title) {
        var entry = find(id);
        if (entry == null) {
            return null;
        }
        if (title == null || title.isBlank()) {
            return entry;
        }
        var renamed = new WorkspaceEntry(entry.id(), entry.path(), title);
        entries.set(entries.indexOf(entry), renamed);
        persist();
        return renamed;
    }

    /** 移除登记（不动磁盘）；id 不存在返回 false。 */
    synchronized boolean remove(String id) {
        var entry = find(id);
        if (entry == null) {
            return false;
        }
        entries.remove(entry);
        persist();
        return true;
    }

    private static Path resolveDir(String path) {
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("Workspace path required");
        }
        Path dir;
        try {
            dir = Path.of(path).toRealPath();
        } catch (IOException e) {
            throw new IllegalArgumentException("Workspace path not found: " + path);
        }
        if (!Files.isDirectory(dir)) {
            throw new IllegalArgumentException("Not a directory: " + path);
        }
        return dir;
    }

    private static String normalize(Path dir) {
        try {
            return dir.toRealPath().toString();
        } catch (IOException e) {
            return dir.toAbsolutePath().normalize().toString();
        }
    }

    private void load() {
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            var node = mapper.readTree(Files.readAllBytes(file));
            if (node == null) {
                return;
            }
            // 旧格式：顶层数组；新格式：{ defaultWorkspaceId, workspaces }。
            if (node.isArray()) {
                loadEntries(node);
            } else if (node.isObject()) {
                var id = node.get("defaultWorkspaceId");
                if (id != null) {
                    defaultWorkspaceId = id.asString();
                }
                var list = node.get("workspaces");
                if (list != null && list.isArray()) {
                    loadEntries(list);
                }
            }
        } catch (IOException e) {
            // 登记文件损坏时以空表启动（不阻断 web UI）。
            entries.clear();
            defaultWorkspaceId = null;
        }
    }

    private void loadEntries(JsonNode array) {
        for (var item : array) {
            var id = item.get("id");
            var path = item.get("path");
            if (id == null || path == null) {
                continue;
            }
            var title = item.get("title");
            // 目录已不存在时跳过：登记不能指向无效路径（磁盘未被本类删除）。
            if (!Files.isDirectory(Path.of(path.asString()))) {
                continue;
            }
            entries.add(new WorkspaceEntry(id.asString(), path.asString(),
                title == null ? Path.of(path.asString()).getFileName().toString()
                    : title.asString()));
        }
    }

    private void persist() {
        try {
            Files.createDirectories(file.getParent());
            ObjectNode root = mapper.createObjectNode();
            if (defaultWorkspaceId != null) {
                root.put("defaultWorkspaceId", defaultWorkspaceId);
            }
            ArrayNode array = root.putArray("workspaces");
            for (var entry : entries) {
                ObjectNode node = array.addObject();
                node.put("id", entry.id());
                node.put("path", entry.path());
                node.put("title", entry.title());
            }
            var tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, mapper.writeValueAsString(root));
            Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot persist workspaces: " + e.getMessage(), e);
        }
    }
}
