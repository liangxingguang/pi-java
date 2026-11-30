package com.pijava.coding.agent.core;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/** B305：{@code notices.*} 四键、旧键迁移与单键写回（pi 88c6e00f7）。 */
class SettingsNoticesTest {

    @TempDir
    Path dir;

    private SettingsManager manager() {
        return SettingsManager.withStorage(new FileSettingsStorage(dir, dir));
    }

    @Test
    void defaultsAreAllOff() {
        var notices = manager().getNotices();
        assertThat(notices.value("cacheMisses")).isFalse();
        assertThat(notices.value("cacheWarming")).isFalse();
        assertThat(notices.value("compactionCosts")).isFalse();
        assertThat(notices.value("reasoningDrops")).isFalse();
    }

    @Test
    void legacyKeyMigratesToFourKeysAndIsDeleted() throws Exception {
        Files.writeString(dir.resolve("settings.json"),
            "{\"showCacheMissNotices\": true, \"notices\": {\"cacheWarming\": false}}");

        var manager = manager();
        var notices = manager.getNotices();
        assertThat(notices.value("cacheMisses")).isTrue();
        assertThat(notices.value("cacheWarming")).isFalse();
        assertThat(notices.value("compactionCosts")).isTrue();
        assertThat(notices.value("reasoningDrops")).isTrue();

        // 迁移在内存生效；下一次保存（pi 同）把旧键删除、四键落盘。
        manager.setNotice("cacheWarming", false);
        assertThat(Files.readString(dir.resolve("settings.json")))
            .doesNotContain("showCacheMissNotices");
        assertThat(manager().uiPrefs().getNotice("cacheMisses")).isTrue();
    }

    @Test
    void setNoticeWritesOnlyThatKey() throws Exception {
        var manager = manager();
        manager.setNotice("cacheMisses", true);

        assertThat(manager.getNotices().value("cacheMisses")).isTrue();
        assertThat(manager.getNotices().value("cacheWarming")).isFalse();
        var text = Files.readString(dir.resolve("settings.json"));
        assertThat(text).contains("\"cacheMisses\" : true");
        assertThat(text).doesNotContain("cacheWarming");
    }
}
