package com.pijava.ai.auth;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;

/**
 * 凭证文件的 JVM 内锁 key：必须与文件/父目录是否已创建无关。
 *
 * <p>直接用 {@code path.toRealPath()} 会在文件不存在时抛异常并退回普通绝对路径；
 * Windows 的 8.3 短名（GitHub runner 常见 {@code RUNNER~1}）在文件创建后被展开，
 * 两次得到不同 key ⇒ 两个实例各拿一把 JVM 内锁 ⇒ {@code OverlappingFileLockException}。
 * 这里只解析最近的存在祖先，再逐段拼回其余名字，消除存在性依赖。</p>
 */
final class CredentialLockKeys {

    private CredentialLockKeys() {
    }

    /** 返回对同一文件稳定、且不依赖其存在性的 key。 */
    static Path of(Path path) {
        var absolute = path.toAbsolutePath().normalize();
        var ancestor = absolute;
        var suffix = new ArrayDeque<Path>();
        while (ancestor != null && !Files.exists(ancestor)) {
            var name = ancestor.getFileName();
            if (name == null) {
                break;
            }
            suffix.addFirst(name);
            ancestor = ancestor.getParent();
        }
        if (ancestor == null) {
            return absolute;
        }
        try {
            var key = ancestor.toRealPath();
            for (var part : suffix) {
                key = key.resolve(part);
            }
            return key;
        } catch (IOException e) {
            return absolute;
        }
    }
}
