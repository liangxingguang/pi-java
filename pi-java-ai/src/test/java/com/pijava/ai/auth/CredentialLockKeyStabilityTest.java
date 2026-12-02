package com.pijava.ai.auth;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 回归：JVM 内锁的 key 不能随「文件是否已存在」改变。
 *
 * <p>文件不存在时走绝对路径回退，创建后 {@code toRealPath()} 会展开 8.3 短名/符号链接；
 * 两种拼写得到不同 key ⇒ 两个实例各拿一把 JVM 内锁 ⇒
 * {@code OverlappingFileLockException}（GitHub Windows runner 的 {@code RUNNER~1}
 * 就是同一类分叉）。Windows 用短名、其他平台用符号链接确定性复现。</p>
 */
class CredentialLockKeyStabilityTest {

    @TempDir
    Path dir;

    @Test
    void apiKeyStoreKeySurvivesFileCreation() throws Exception {
        var layout = aliasedLayout("auth.json");
        var store = new FileCredentialStore(layout.alias());
        var before = store.lockKey();

        Files.writeString(layout.real().resolve("auth.json"), "{}");

        assertThat(store.lockKey()).isEqualTo(before);
    }

    @Test
    void oauthStoreKeySurvivesFileCreation() throws Exception {
        var layout = aliasedLayout("auth-oauth.json");
        var store = new OAuthCredentialStore(layout.alias());
        var before = store.lockKey();

        Files.writeString(layout.real().resolve("auth-oauth.json"), "{}");

        assertThat(store.lockKey()).isEqualTo(before);
    }

    private AliasedLayout aliasedLayout(String fileName) throws Exception {
        var real = Files.createDirectories(dir.resolve(fileName + "-real"));
        Path alias = windows() ? shortPath(real) : symbolicAlias(real, fileName);
        return new AliasedLayout(real, alias.resolve(fileName));
    }

    private static boolean windows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    private static Path symbolicAlias(Path real, String fileName) throws Exception {
        var alias = real.getParent().resolve(fileName + "-alias");
        try {
            Files.createSymbolicLink(alias, real);
            return alias;
        } catch (UnsupportedOperationException | IOException e) {
            Assumptions.assumeTrue(false, "symlinks unavailable: " + e);
            return alias;
        }
    }

    private static Path shortPath(Path real) throws Exception {
        if (real.toString().contains(" ")) {
            Assumptions.assumeTrue(false, "temp path has spaces; short-name probe skipped");
        }
        var process = new ProcessBuilder(List.of("cmd", "/c",
            "for %I in (" + real + ") do @echo %~sI"))
            .redirectErrorStream(true)
            .start();
        var out = new String(process.getInputStream().readAllBytes(),
            StandardCharsets.UTF_8).trim();
        assertThat(process.waitFor()).isZero();
        Assumptions.assumeTrue(!out.isBlank() && !out.contains(" "),
            "8.3 short name unavailable: " + out);
        return Path.of(out);
    }

    private record AliasedLayout(Path real, Path alias) {
    }
}
