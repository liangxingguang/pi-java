package com.pijava.tui.component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.pijava.tui.util.KittyImageRegistry;
import com.pijava.tui.util.TerminalCapabilities;
import com.pijava.tui.util.TerminalImage;

import dev.tamboui.layout.Rect;
import dev.tamboui.terminal.Frame;

/**
 * 视口内联图片装配（L7 W7，R14/S2d）：从本帧 {@link RenderRow} 收集图片锚点，
 * 并把落在视口内的锚点经 {@link ImageElement} 的原始输出通道绘制。
 *
 * <p>S2：Kitty 走 pi {@code terminal-image.ts} 的两段模型——首帧
 * {@code a=t} 传输一次，之后 placement-only；滚出视口顶部时按
 * {@code cropKittyImageLine} 的 {@code y/h/r} 源窗裁剪（不再缩放整图），
 * 每帧先删 placement 并由 {@link KittyImageRegistry} 淘汰离屏缓存。</p>
 */
final class ImageRenderSupport {

    /** 绝对行号＋图片载荷。 */
    record Anchor(int row, ImagePlacement placement) {}

    /** 视口裁剪结果：屏幕顶行、隐藏行、可见行与源像素窗口。 */
    record Crop(int top, int hiddenRows, int visibleRows, int sourceY, int sourceHeight) {}

    private static final int DEFAULT_CELL_W = 9;
    private static final int DEFAULT_CELL_H = 18;

    private ImageRenderSupport() {}

    /** 收集本帧图片首行锚点。 */
    static List<Anchor> collect(List<RenderRow> rows) {
        var anchors = new ArrayList<Anchor>();
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).image() != null) {
                anchors.add(new Anchor(i, rows.get(i).image()));
            }
        }
        return List.copyOf(anchors);
    }

    /** 计算图片在视口内的可见窗口（不可见 ⇒ null）。 */
    static Crop crop(int anchorRow, int offset, int areaHeight, ImagePlacement image) {
        int rows = Math.max(1, image.rows());
        int screenRow = anchorRow - offset;
        if (screenRow >= areaHeight) {
            return null;
        }
        int hiddenRows = Math.max(0, -screenRow);
        if (hiddenRows >= rows) {
            return null;
        }
        int top = Math.max(0, screenRow);
        int visibleRows = Math.min(rows - hiddenRows, areaHeight - top);
        if (visibleRows <= 0) {
            return null;
        }
        int heightPx = image.heightPx() > 0 ? image.heightPx() : rows * DEFAULT_CELL_H;
        int sourceY = (int) Math.floor(heightPx * (double) hiddenRows / rows);
        int sourceEnd = (int) Math.ceil(heightPx * (hiddenRows + (double) visibleRows) / rows);
        int sourceHeight = Math.max(1, Math.min(heightPx, sourceEnd) - sourceY);
        return new Crop(top, hiddenRows, visibleRows, sourceY, sourceHeight);
    }

    /** 绘制视口内图片（Kitty 复用传输＋裁剪；iTerm2/旧路径整图编码）。 */
    static void render(Frame frame, Rect area, int contentWidth, int offset,
                       List<Anchor> anchors) {
        var protocol = TerminalCapabilities.get().images();
        if (protocol == null) {
            return;
        }
        boolean kitty = protocol == TerminalCapabilities.ImageProtocol.KITTY;
        var registry = KittyImageRegistry.get();
        var visibleIds = new LinkedHashSet<Integer>();
        var plans = new ArrayList<Plan>();
        for (var anchor : anchors) {
            var image = anchor.placement();
            var crop = crop(anchor.row(), offset, area.height(), image);
            if (crop == null) {
                continue;
            }
            int width = Math.max(1, Math.min(image.columns(), contentWidth));
            String sequence = kitty ? kittySequence(registry, image, width, crop, visibleIds) : null;
            plans.add(new Plan(image, width, crop.top(), crop.visibleRows(), sequence));
        }
        if (kitty) {
            var prelude = new StringBuilder();
            if (registry.hadVisibleImages() || !visibleIds.isEmpty()) {
                prelude.append(TerminalImage.deleteAllKittyPlacements());
            }
            for (int imageId : registry.evictOffscreen(visibleIds)) {
                prelude.append(TerminalImage.deleteKittyImage(imageId));
            }
            registry.noteVisible(visibleIds);
            if (prelude.length() > 0) {
                frame.renderWidget(new RawSequenceElement(prelude.toString()),
                    new Rect(area.x(), area.y(), 1, 1));
            }
        }
        for (var plan : plans) {
            var image = plan.image();
            var fitted = new ImagePlacement(image.base64(), image.mimeType(), image.filename(),
                plan.width(), plan.rows(), image.imageId(), image.widthPx(), image.heightPx());
            frame.renderWidget(new ImageElement(fitted, plan.sequence()),
                new Rect(area.x(), area.y() + plan.top(), plan.width(), plan.rows()));
        }
    }

    private static String kittySequence(KittyImageRegistry registry, ImagePlacement image,
                                        int width, Crop crop, Set<Integer> visibleIds) {
        int imageId = image.imageId();
        if (imageId <= 0) {
            return null;
        }
        visibleIds.add(imageId);
        int widthPx = image.widthPx() > 0 ? image.widthPx() : image.columns() * DEFAULT_CELL_W;
        int heightPx = image.heightPx() > 0 ? image.heightPx() : image.rows() * DEFAULT_CELL_H;
        var entry = new KittyImageRegistry.Entry(Math.max(1, image.columns()),
            Math.max(1, image.rows()), widthPx, heightPx,
            image.base64().length() + 64, (long) widthPx * heightPx * 4);
        boolean first = registry.needsTransmission(imageId, entry);
        boolean full = crop.hiddenRows() == 0 && crop.visibleRows() == image.rows();
        String placement = full
            ? TerminalImage.placeKitty(imageId, width, crop.visibleRows(), 0, 0)
            : TerminalImage.placeKitty(imageId, width, crop.visibleRows(),
                crop.sourceY(), crop.sourceHeight());
        return first ? TerminalImage.transmitKitty(image.base64(), imageId) + placement : placement;
    }

    private record Plan(ImagePlacement image, int width, int top, int rows, String sequence) {}
}
