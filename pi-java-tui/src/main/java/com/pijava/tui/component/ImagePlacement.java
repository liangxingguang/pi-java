package com.pijava.tui.component;

/**
 * 一条可渲染图片的载荷（L7 W7，R14/S2d）：base64 数据、MIME、文件名、已换算
 * 的单元格尺寸与源像素尺寸。图片行在 {@link LogicalLine}/{@link RenderRow} 上
 * 携带本记录，由 {@link ChatViewportElement} 在视口内交给 {@link ImageElement}
 * 直写终端；像素尺寸用于滚动裁剪（pi {@code cropKittyImageLine} 的 y/h 源窗）。
 *
 * @param base64   base64 图片数据
 * @param mimeType 图片 MIME
 * @param filename 原文件名（可空，降级链接用）
 * @param columns  占用列数
 * @param rows     占用行数
 * @param imageId  Kitty 图片 ID（非 Kitty／0 ≙ 无）
 * @param widthPx  源图宽（像素；0 ≙ 未知）
 * @param heightPx 源图高（像素；0 ≙ 未知）
 */
public record ImagePlacement(String base64, String mimeType, String filename,
                             int columns, int rows, int imageId,
                             int widthPx, int heightPx) {

    /** 无像素尺寸的旧构造（裁剪按默认单元格高度折算）。 */
    public ImagePlacement(String base64, String mimeType, String filename,
                          int columns, int rows, int imageId) {
        this(base64, mimeType, filename, columns, rows, imageId, 0, 0);
    }

    /** 钳到更窄的可用宽度：列变窄、行按比例缩放（至少 1 行）。 */
    public ImagePlacement fitWidth(int maxColumns) {
        if (maxColumns <= 0 || maxColumns >= columns) {
            return this;
        }
        int fittedColumns = Math.max(1, maxColumns);
        int fittedRows = Math.max(1, (int) Math.round(rows * (fittedColumns / (double) columns)));
        return new ImagePlacement(base64, mimeType, filename, fittedColumns, fittedRows,
            imageId, widthPx, heightPx);
    }
}
