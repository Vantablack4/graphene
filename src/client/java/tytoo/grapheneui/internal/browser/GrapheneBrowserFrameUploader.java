package tytoo.grapheneui.internal.browser;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.GpuTexture;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;

final class GrapheneBrowserFrameUploader {
    private static final int BYTES_PER_PIXEL = GpuFormat.RGBA8_UNORM.blockSize();
    private static final double DIRTY_RECT_FULL_UPLOAD_THRESHOLD = 0.45D;

    private final boolean transparent;
    private final GrapheneBrowserPerformanceMetrics performanceMetrics;
    private ByteBuffer uploadScratch;

    GrapheneBrowserFrameUploader(boolean transparent, GrapheneBrowserPerformanceMetrics performanceMetrics) {
        this.transparent = transparent;
        this.performanceMetrics = performanceMetrics;
    }

    void uploadIfNeeded(GrapheneBrowserGpuTexture texture, GraphenePaintBuffer.UploadView frame) {
        if (texture.isUploaded(frame.frameVersion())) {
            return;
        }

        long startedAt = performanceMetrics == null ? 0L : System.nanoTime();
        long previousVersion = texture.lastUploadedVersion();
        boolean fullUpload = requiresFullUpload(
                previousVersion,
                frame.fullReRender(),
                frame.dirtyRects(),
                frame.width(),
                frame.height()
        );
        long uploadedBytes;
        if (fullUpload) {
            uploadRgbaFullFrame(texture.texture(), frame.buffer(), frame.width(), frame.height());
            uploadedBytes = performanceMetrics == null
                    ? 0L
                    : (long) frame.width() * frame.height() * BYTES_PER_PIXEL;
        } else {
            uploadDirtyRects(texture.texture(), frame.buffer(), frame.dirtyRects(), frame.width());
            uploadedBytes = performanceMetrics == null
                    ? 0L
                    : dirtyBytes(frame.dirtyRects());
        }

        texture.markUploaded(frame.frameVersion());
        if (performanceMetrics != null) {
            long coalescedFrames = previousVersion < 0L
                    ? 0L
                    : Math.max(0L, frame.frameVersion() - previousVersion - 1L);
            performanceMetrics.recordUpload(
                    fullUpload,
                    uploadedBytes,
                    coalescedFrames,
                    frame.historyFallback(),
                    System.nanoTime() - startedAt
            );
        }
    }

    CompletableFuture<BufferedImage> createScreenshot(GraphenePaintBuffer.Snapshot snapshot) {
        GraphenePaintBuffer.FrameView mainFrame = snapshot.mainFrame();
        GraphenePaintBuffer.PopupFrameView popupFrame = snapshot.popupFrame();
        if (mainFrame == null) {
            return CompletableFuture.failedFuture(new IllegalStateException("No browser frame available"));
        }

        int width = mainFrame.width();
        int height = mainFrame.height();
        int[] pixels = new int[width * height];
        decodeInto(
                pixels,
                width,
                height,
                0,
                0,
                mainFrame.width(),
                mainFrame.height(),
                mainFrame.buffer(),
                0,
                0,
                mainFrame.width(),
                mainFrame.height()
        );

        if (popupFrame != null) {
            Rectangle popupRect = popupFrame.popupRect();
            Rectangle visiblePopupRect = GrapheneBrowserRenderBounds.intersect(
                    popupRect.x,
                    popupRect.y,
                    popupRect.width,
                    popupRect.height,
                    0,
                    0,
                    width,
                    height
            );
            if (visiblePopupRect != null) {
                decodeInto(
                        pixels,
                        width,
                        height,
                        visiblePopupRect.x,
                        visiblePopupRect.y,
                        popupFrame.width(),
                        popupFrame.height(),
                        popupFrame.buffer(),
                        visiblePopupRect.x - popupRect.x,
                        visiblePopupRect.y - popupRect.y,
                        visiblePopupRect.width,
                        visiblePopupRect.height
                );
            }
        }

        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, width, height, pixels, 0, width);
        return CompletableFuture.completedFuture(image);
    }

    void close() {
        uploadScratch = null;
    }

    static boolean shouldUploadFullFrame(Rectangle[] dirtyRects, int frameWidth, int frameHeight) {
        GrapheneDirtyRegion damage = GrapheneDirtyRegion.from(dirtyRects, frameWidth, frameHeight);
        if (damage.isFull()) {
            return true;
        }

        long fullFramePixels = (long) frameWidth * frameHeight;
        long dirtyPixels = damage.pixelCount(frameWidth, frameHeight);
        return (double) dirtyPixels / fullFramePixels >= DIRTY_RECT_FULL_UPLOAD_THRESHOLD;
    }

    static boolean requiresFullUpload(
            long previousVersion,
            boolean fullReRender,
            Rectangle[] dirtyRects,
            int frameWidth,
            int frameHeight
    ) {
        return previousVersion < 0L
                || fullReRender
                || shouldUploadFullFrame(dirtyRects, frameWidth, frameHeight);
    }

    private long dirtyBytes(Rectangle[] dirtyRects) {
        long bytes = 0L;
        for (Rectangle dirtyRect : dirtyRects) {
            bytes += (long) dirtyRect.width * dirtyRect.height * BYTES_PER_PIXEL;
        }
        return bytes;
    }

    /**
     * Uploads a frame the paint buffer already converted to RGBA straight from its slot: no conversion pass and no
     * scratch copy on the render thread.
     */
    private static void uploadRgbaFullFrame(GpuTexture texture, ByteBuffer buffer, int frameWidth, int frameHeight) {
        int frameBytes = frameWidth * frameHeight * BYTES_PER_PIXEL;
        ByteBuffer source = buffer.duplicate();
        source.position(0);
        source.limit(frameBytes);
        RenderSystem.getDevice().createCommandEncoder().writeToTexture(
                texture,
                source,
                0,
                0,
                0,
                0,
                frameWidth,
                frameHeight
        );
    }

    private void uploadDirtyRects(GpuTexture texture, ByteBuffer buffer, Rectangle[] dirtyRects, int frameWidth) {
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        for (Rectangle dirtyRect : dirtyRects) {
            // writeToTexture takes no row stride, so a region is packed into the scratch buffer first.
            ByteBuffer packed = ensureScratch(dirtyRect.width * dirtyRect.height * BYTES_PER_PIXEL);
            packed.clear();
            packRegion(buffer, frameWidth, dirtyRect.x, dirtyRect.y, dirtyRect.width, dirtyRect.height, packed);
            packed.flip();
            encoder.writeToTexture(
                    texture,
                    packed,
                    0,
                    0,
                    dirtyRect.x,
                    dirtyRect.y,
                    dirtyRect.width,
                    dirtyRect.height
            );
        }
    }

    private ByteBuffer ensureScratch(int size) {
        if (uploadScratch == null || uploadScratch.capacity() < size) {
            uploadScratch = ByteBuffer.allocateDirect(size);
        }

        uploadScratch.limit(size);
        uploadScratch.position(0);
        return uploadScratch;
    }

    private static void packRegion(ByteBuffer sourceBuffer, int sourceStride, int x, int y, int width, int height, ByteBuffer targetBuffer) {
        ByteBuffer source = sourceBuffer.duplicate();
        int rowBytes = width * BYTES_PER_PIXEL;
        for (int row = 0; row < height; row++) {
            int start = ((y + row) * sourceStride + x) * BYTES_PER_PIXEL;
            source.limit(sourceBuffer.capacity());
            source.position(start);
            source.limit(start + rowBytes);
            targetBuffer.put(source);
        }
    }

    private void decodeInto(
            int[] targetPixels,
            int targetWidth,
            int targetHeight,
            int destinationX,
            int destinationY,
            int sourceStride,
            int sourceHeight,
            ByteBuffer sourceBuffer,
            int sourceX,
            int sourceY,
            int width,
            int height
    ) {
        Rectangle visibleRect = GrapheneBrowserRenderBounds.intersect(destinationX, destinationY, width, height, 0, 0, targetWidth, targetHeight);
        if (visibleRect == null) {
            return;
        }

        int clippedSourceX = sourceX + visibleRect.x - destinationX;
        int clippedSourceY = sourceY + visibleRect.y - destinationY;
        int visibleWidth = Math.min(visibleRect.width, sourceStride - clippedSourceX);
        int visibleHeight = Math.min(visibleRect.height, sourceHeight - clippedSourceY);
        if (visibleWidth <= 0 || visibleHeight <= 0) {
            return;
        }

        for (int row = 0; row < visibleHeight; row++) {
            int sourceIndex = ((clippedSourceY + row) * sourceStride + clippedSourceX) * BYTES_PER_PIXEL;
            int targetIndex = (visibleRect.y + row) * targetWidth + visibleRect.x;
            for (int column = 0; column < visibleWidth; column++) {
                int red = sourceBuffer.get(sourceIndex) & 0xFF;
                int green = sourceBuffer.get(sourceIndex + 1) & 0xFF;
                int blue = sourceBuffer.get(sourceIndex + 2) & 0xFF;
                int alpha = transparent ? sourceBuffer.get(sourceIndex + 3) & 0xFF : 0xFF;
                targetPixels[targetIndex + column] = (alpha << 24) | (red << 16) | (green << 8) | blue;
                sourceIndex += BYTES_PER_PIXEL;
            }
        }
    }
}
