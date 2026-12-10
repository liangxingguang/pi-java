package com.pijava.web;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 工作区登记（web 独有面）：持久化、幂等、重命名、移除不动磁盘。 */
class WorkspaceRegistryTest {

    @TempDir
    Path tempDir;

    @Test
    void addPersistsAndReloads() throws Exception {
        var dir = Files.createDirectories(tempDir.resolve("project-a"));
        var file = tempDir.resolve("workspaces.json");
        var registry = new WorkspaceRegistry(file);

        var entry = registry.add(dir.toString(), "Alpha");

        assertThat(entry.id()).isNotBlank();
        assertThat(entry.title()).isEqualTo("Alpha");
        var reloaded = new WorkspaceRegistry(file);
        assertThat(reloaded.list()).hasSize(1);
        assertThat(reloaded.list().get(0).id()).isEqualTo(entry.id());
    }

    @Test
    void addIsIdempotentByRealPath() throws Exception {
        var dir = Files.createDirectories(tempDir.resolve("project-b"));
        var registry = new WorkspaceRegistry(tempDir.resolve("workspaces.json"));

        var first = registry.add(dir.toString(), "B");
        var second = registry.add(dir.resolve(".").toString(), "ignored");

        assertThat(second.id()).isEqualTo(first.id());
        assertThat(registry.list()).hasSize(1);
    }

    @Test
    void renameAndRemoveDoNotTouchDisk() throws Exception {
        var dir = Files.createDirectories(tempDir.resolve("project-c"));
        var registry = new WorkspaceRegistry(tempDir.resolve("workspaces.json"));
        var entry = registry.add(dir.toString(), "C");

        assertThat(registry.rename(entry.id(), "Renamed").title()).isEqualTo("Renamed");
        assertThat(registry.remove(entry.id())).isTrue();
        assertThat(registry.list()).isEmpty();
        assertThat(Files.isDirectory(dir)).isTrue();
    }

    @Test
    void ensureDefaultCreatesOnceAndSurvivesDelete() throws Exception {
        var dir = Files.createDirectories(tempDir.resolve("cwd"));
        var file = tempDir.resolve("workspaces.json");
        var registry = new WorkspaceRegistry(file);

        var base = registry.ensureDefault(dir.toString());

        assertThat(base.title()).isEqualTo(WorkspaceRegistry.DEFAULT_TITLE);
        assertThat(registry.defaultId()).isEqualTo(base.id());
        // 再次调用幂等；删除默认登记后 id 保留、不重建（对齐 dsh）。
        assertThat(registry.ensureDefault(dir.toString())).isNull();
        assertThat(registry.remove(base.id())).isTrue();
        assertThat(registry.defaultId()).isEqualTo(base.id());
        var reloaded = new WorkspaceRegistry(file);
        assertThat(reloaded.defaultId()).isEqualTo(base.id());
        assertThat(reloaded.list()).isEmpty();
    }

    @Test
    void nonDirectoryIsRejected() {
        var registry = new WorkspaceRegistry(tempDir.resolve("workspaces.json"));
        assertThatThrownBy(() -> registry.add(tempDir.resolve("missing").toString(), "X"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("not found");
    }
}
