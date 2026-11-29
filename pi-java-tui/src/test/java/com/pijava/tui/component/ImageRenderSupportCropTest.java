package com.pijava.tui.component;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** S2：Kitty 滚动裁剪的源窗计算（pi cropKittyImageLine 的 y/h/r 对位）。 */
class ImageRenderSupportCropTest {

    private static ImagePlacement image(int rows, int heightPx) {
        return new ImagePlacement("QUJD", "image/png", null, 10, rows, 7, 720, heightPx);
    }

    @Test
    void fullyVisibleImageNeedsNoCrop() {
        var crop = ImageRenderSupport.crop(5, 5, 20, image(4, 720));
        assertThat(crop.top()).isZero();
        assertThat(crop.hiddenRows()).isZero();
        assertThat(crop.visibleRows()).isEqualTo(4);
        assertThat(crop.sourceY()).isZero();
        assertThat(crop.sourceHeight()).isEqualTo(720);
    }

    @Test
    void topScrolledOffImageCropsSourceWindow() {
        var crop = ImageRenderSupport.crop(5, 6, 20, image(4, 720));
        assertThat(crop.top()).isZero();
        assertThat(crop.hiddenRows()).isEqualTo(1);
        assertThat(crop.visibleRows()).isEqualTo(3);
        assertThat(crop.sourceY()).isEqualTo(180);
        assertThat(crop.sourceHeight()).isEqualTo(540);
    }

    @Test
    void bottomClippedImageKeepsTopSourceWindow() {
        var crop = ImageRenderSupport.crop(2, 0, 3, image(4, 720));
        assertThat(crop.top()).isEqualTo(2);
        assertThat(crop.visibleRows()).isEqualTo(1);
        assertThat(crop.sourceY()).isZero();
        assertThat(crop.sourceHeight()).isEqualTo(180);
    }

    @Test
    void offscreenImageHasNoCrop() {
        assertThat(ImageRenderSupport.crop(5, 9, 20, image(4, 720))).isNull();
        assertThat(ImageRenderSupport.crop(5, 0, 4, image(4, 720))).isNull();
    }
}
