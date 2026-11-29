package com.pijava.tui.util;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * L7 W7（R14/S2d）：Kitty 图片元数据与离屏缓存（pi {@code terminal-image.ts}
 * 的 {@code kittyImageMetadata}/{@code uploadedKittyImages} 对位）。
 *
 * <p>图片按内容稳定 ID 只传输一次；后续帧走 placement-only。离屏图片按
 * 张数/传输字节/解码字节三档预算淘汰（pi {@code MAX_CACHED_OFFSCREEN_*}），
 * 淘汰时由调用方发 {@link TerminalImage#deleteKittyImage(int)}。</p>
 */
public final class KittyImageRegistry {

    /** pi tui-alt-screen.ts:78-80 的同值预算。 */
    static final int MAX_CACHED_OFFSCREEN_IMAGES = 16;
    static final long MAX_CACHED_OFFSCREEN_TRANSMISSION_BYTES = 32L * 1024 * 1024;
    static final long MAX_CACHED_OFFSCREEN_DECODED_BYTES = 64L * 1024 * 1024;
    static final int MAX_IMAGES = 1000;

    /** 一条已注册图片的尺寸与成本。 */
    public record Entry(int columns, int rows, int widthPx, int heightPx,
                        int transmissionBytes, long decodedBytes) {}

    private static final KittyImageRegistry INSTANCE = new KittyImageRegistry();

    private final LinkedHashMap<Integer, Entry> entries = new LinkedHashMap<>();
    private int maxRows;
    private int lastVisibleCount;

    private KittyImageRegistry() {}

    /** 测试隔离用独立实例（生产共用 {@link #get()}）。 */
    static KittyImageRegistry newInstance() {
        return new KittyImageRegistry();
    }

    public static KittyImageRegistry get() {
        return INSTANCE;
    }

    /**
     * 首次见到该图片⇒登记并返回 true（调用方发传输序列）；已登记⇒false
     * （只需 placement）。
     */
    public synchronized boolean needsTransmission(int imageId, Entry metadata) {
        var existing = entries.remove(imageId);
        if (existing != null) {
            entries.put(imageId, existing);
            return false;
        }
        entries.put(imageId, metadata);
        maxRows = Math.max(maxRows, metadata.rows());
        if (entries.size() > MAX_IMAGES) {
            var oldest = entries.keySet().iterator().next();
            entries.remove(oldest);
        }
        return true;
    }

    /** 已注册图片的最大行数（pi {@code getMaxKittyImageRows}）。 */
    public synchronized int maxRows() {
        return maxRows;
    }

    /** 本帧是否有可见图片（用于决定是否需要先删旧 placement）。 */
    public synchronized boolean hadVisibleImages() {
        return lastVisibleCount > 0;
    }

    /** 记录本帧可见图片集合（逐帧调用）。 */
    public synchronized void noteVisible(Set<Integer> visible) {
        lastVisibleCount = visible.size();
    }

    /**
     * 超预算时按注册顺序淘汰离屏图片，返回需要发删除序列的 ID。
     */
    public synchronized List<Integer> evictOffscreen(Set<Integer> visible) {
        int offscreenCount = 0;
        long transmissionBytes = 0;
        long decodedBytes = 0;
        for (var entry : entries.entrySet()) {
            if (visible.contains(entry.getKey())) {
                continue;
            }
            offscreenCount++;
            transmissionBytes += entry.getValue().transmissionBytes();
            decodedBytes += entry.getValue().decodedBytes();
        }
        var evicted = new LinkedHashSet<Integer>();
        var iterator = entries.entrySet().iterator();
        while (iterator.hasNext()
            && (offscreenCount > MAX_CACHED_OFFSCREEN_IMAGES
                || transmissionBytes > MAX_CACHED_OFFSCREEN_TRANSMISSION_BYTES
                || decodedBytes > MAX_CACHED_OFFSCREEN_DECODED_BYTES)) {
            var next = iterator.next();
            if (visible.contains(next.getKey())) {
                continue;
            }
            evicted.add(next.getKey());
            offscreenCount--;
            transmissionBytes -= next.getValue().transmissionBytes();
            decodedBytes -= next.getValue().decodedBytes();
            iterator.remove();
        }
        return List.copyOf(evicted);
    }

    /** 清空登记（进程退出/测试隔离）。 */
    public synchronized void clear() {
        entries.clear();
        maxRows = 0;
        lastVisibleCount = 0;
    }
}
