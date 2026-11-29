package com.pijava.tui.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

/** B301：隐藏命令拦截——不进 slash 注册表，全屏开 overlay，inline 回落文本。 */
class BrandCommandRouterTest {

    @Test
    void announceCommandAppendsCard() {
        var appended = new AtomicReference<String>();
        var overlays = new AtomicInteger();

        var handled = BrandCommandRouter.tryHandle("/pijavahi", appended::set,
            overlays::incrementAndGet, () -> true);

        assertThat(handled).isTrue();
        assertThat(appended.get()).contains("pi-java").contains("Pure Java coding agent");
        assertThat(overlays.get()).isZero();
    }

    @Test
    void logoCommandInFullscreenOpensOverlay() {
        var appended = new AtomicReference<String>();
        var overlays = new AtomicInteger();

        var handled = BrandCommandRouter.tryHandle("/pijavalogo", appended::set,
            overlays::incrementAndGet, () -> true);

        assertThat(handled).isTrue();
        assertThat(overlays.get()).isEqualTo(1);
        assertThat(appended.get()).isNull();
    }

    @Test
    void logoCommandInlineFallsBackToText() {
        var appended = new AtomicReference<String>();
        var overlays = new AtomicInteger();

        var handled = BrandCommandRouter.tryHandle("/pijavalogo", appended::set,
            overlays::incrementAndGet, () -> false);

        assertThat(handled).isTrue();
        assertThat(overlays.get()).isZero();
        assertThat(appended.get()).contains("pi-java").contains("Pure Java");
    }

    @Test
    void ordinaryCommandsPassThrough() {
        var appended = new AtomicReference<String>();

        assertThat(BrandCommandRouter.tryHandle("/help", appended::set, () -> { }, () -> true))
            .isFalse();
        assertThat(BrandCommandRouter.tryHandle("hello", appended::set, () -> { }, () -> true))
            .isFalse();
        assertThat(appended.get()).isNull();
    }
}
