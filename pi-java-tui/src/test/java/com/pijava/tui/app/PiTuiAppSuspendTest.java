package com.pijava.tui.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;

import com.pijava.coding.agent.cli.ArgsParser;
import com.pijava.coding.agent.core.AgentSession;
import com.pijava.coding.agent.core.KeybindingsManager;
import com.pijava.coding.agent.modes.InteractiveMode;
import com.pijava.tui.screen.ChatScreen;
import com.pijava.tui.support.ScriptedChatProvider;
import com.pijava.tui.util.TuiEventDispatcher;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.tui.event.KeyModifiers;

/**
 * B297（K12）：{@code Ctrl+Z} 经全局 resolve 命中 {@code app.suspend} 并调用
 * 注入的挂起动作（真实挂起由 {@link SuspendControllerTest} 覆盖，避免停测试 JVM）。
 */
class PiTuiAppSuspendTest {

    @TempDir
    Path tmp;

    private AgentSession session;
    private PiTuiApp app;
    private ClassLoader previousTccl;

    @AfterEach
    void tearDown() {
        if (previousTccl != null) {
            Thread.currentThread().setContextClassLoader(previousTccl);
            previousTccl = null;
        }
        if (session != null) {
            session.close();
            session = null;
        }
    }

    private void newRig(String osName) throws Exception {
        var servicesDir = Files.createDirectories(tmp.resolve("META-INF/services"));
        Files.writeString(servicesDir.resolve("com.pijava.ai.provider.ProviderFactory"),
            ScriptedChatProvider.Factory.class.getName() + "\n");
        Path testClasses = Path.of(getClass().getProtectionDomain()
            .getCodeSource().getLocation().toURI());
        previousTccl = Thread.currentThread().getContextClassLoader();
        Thread.currentThread().setContextClassLoader(new URLClassLoader(
            new java.net.URL[] {tmp.toUri().toURL(), testClasses.toUri().toURL()},
            previousTccl));
        var home = Files.createTempDirectory("pi-suspend-home");
        var sessionDir = Files.createTempDirectory("pi-suspend-session");
        var args = ArgsParser.parse(new String[] {"--provider", "scripted",
            "--model", "hello", "--session-dir", sessionDir.toString()});
        String savedHome = System.getProperty("user.home");
        System.setProperty("user.home", home.toString());
        try {
            session = AgentSession.create(args);
        } finally {
            System.setProperty("user.home", savedHome);
        }
        var chatScreen = new ChatScreen();
        var dispatcher = new TuiEventDispatcher();
        String savedOs = System.getProperty("os.name");
        KeybindingsManager keys;
        try {
            System.setProperty("os.name", osName);
            keys = new KeybindingsManager();
        } finally {
            System.setProperty("os.name", savedOs);
        }
        app = new PiTuiApp(new InteractiveMode(session), chatScreen, keys, dispatcher);
    }

    @Test
    void ctrlZRunsTheInjectedSuspendAction() throws Exception {
        newRig("Linux");
        int[] calls = {0};
        app.suspendAction = () -> calls[0]++;

        app.onInlineEvent(KeyEvent.ofChar('z', KeyModifiers.CTRL));

        assertThat(calls[0]).isEqualTo(1);
    }

    @Test
    void plainZDoesNotSuspend() throws Exception {
        newRig("Linux");
        int[] calls = {0};
        app.suspendAction = () -> calls[0]++;

        app.onInlineEvent(KeyEvent.ofChar('z', KeyModifiers.NONE));

        assertThat(calls[0]).isZero();
    }

    @Test
    void nativeWindowsHasNoSuspendBinding() throws Exception {
        newRig("Windows 11");
        int[] calls = {0};
        app.suspendAction = () -> calls[0]++;

        app.onInlineEvent(KeyEvent.ofChar('z', KeyModifiers.CTRL));

        assertThat(calls[0]).isZero();
    }
}
