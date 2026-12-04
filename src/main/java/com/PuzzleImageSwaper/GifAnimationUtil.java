package com.PuzzleImageSwaper;

import lombok.extern.slf4j.Slf4j;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * GIF + image helper utilities:
 * - Decode animated GIF frames and their per-frame delays
 * - Composite partial GIF frames into full logical-screen frames
 * - Compute which frame index should be displayed at a given time
 * - Scale and split images into a grid
 */
@Slf4j
public final class GifAnimationUtil
{
    private GifAnimationUtil() {}

    /**
     * GIF metadata delayTime is in 1/100th seconds -> 10ms.
     */
    public static final int GIF_DELAY_UNIT_MS = 10;
    public static final int DEFAULT_GIF_FRAME_DELAY_MS = 100;

    private static final int MAX_FRAME_COUNT = 200;
    private static final long MAX_CANVAS_PIXELS = 16_777_216L;
    private static final long MAX_TOTAL_FRAME_PIXELS = 100_000_000L;

    /**
     * Decoded animation container.
     * framesTiles[i] contains the already-split tiles for that frame.
     */
    public static final class Animation
    {
        public final BufferedImage[][] framesTiles;
        public final int[] frameDurationsMs;
        public final int totalDurationMs;

        public Animation(BufferedImage[][] framesTiles, int[] frameDurationsMs, int totalDurationMs)
        {
            this.framesTiles = framesTiles;
            this.frameDurationsMs = frameDurationsMs;
            this.totalDurationMs = totalDurationMs;
        }

        public int getFrameCount()
        {
            return framesTiles.length;
        }
    }

    /**
     * Decode a GIF into composited frames, each scaled to targetSize x targetSize
     * and split into rows x cols tiles.
     *
     * GIF disposal-to-background is treated as transparent so transparent artwork
     * remains transparent when drawn by the plugin overlay.
     */
    public static Animation decodeGifToTiles(
            File gifFile,
            int targetSize,
            int rows,
            int cols,
            int maxFrames) throws Exception
    {
        if (gifFile == null)
        {
            throw new IllegalArgumentException("gifFile must not be null");
        }
        if (targetSize <= 0 || rows <= 0 || cols <= 0)
        {
            throw new IllegalArgumentException("Image size and tile grid dimensions must be positive");
        }
        if (maxFrames <= 0)
        {
            throw new IllegalArgumentException("maxFrames must be positive");
        }

        Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName("gif");
        if (!readers.hasNext())
        {
            throw new IllegalStateException("No GIF ImageReader available in this JVM");
        }

        ImageReader reader = readers.next();
        try (ImageInputStream stream = ImageIO.createImageInputStream(gifFile))
        {
            if (stream == null)
            {
                throw new IllegalStateException(
                        "ImageIO.createImageInputStream returned null for "
                                + gifFile.getAbsolutePath()
                );
            }

            reader.setInput(stream, false);

            int reportedFrameCount = -1;
            try
            {
                reportedFrameCount = reader.getNumImages(true);
            }
            catch (Exception ex)
            {
                log.debug("Could not determine GIF frame count for {}: {}",
                        gifFile.getAbsolutePath(), ex.toString());
            }

            int frameLimit = Math.min(maxFrames, MAX_FRAME_COUNT);
            if (reportedFrameCount >= 0)
            {
                frameLimit = Math.min(frameLimit, reportedFrameCount);
            }

            if (frameLimit == 0)
            {
                return new Animation(new BufferedImage[0][], new int[0], 0);
            }

            FrameInfo firstFrameInfo = readFrameInfo(reader, 0);
            int[] logicalScreen = readLogicalScreenSize(reader.getStreamMetadata());

            int canvasWidth = logicalScreen[0] > 0
                    ? logicalScreen[0]
                    : firstFrameInfo.left + firstFrameInfo.width;
            int canvasHeight = logicalScreen[1] > 0
                    ? logicalScreen[1]
                    : firstFrameInfo.top + firstFrameInfo.height;

            validateDimensions(canvasWidth, canvasHeight, "GIF logical screen");

            BufferedImage canvas = new BufferedImage(
                    canvasWidth,
                    canvasHeight,
                    BufferedImage.TYPE_INT_ARGB
            );

            List<BufferedImage[]> framesTiles = new ArrayList<>();
            List<Integer> frameDurations = new ArrayList<>();
            long decodedPixelBudget = 0L;

            String previousDisposalMethod = "none";
            FrameInfo previousFrameInfo = null;
            BufferedImage previousCanvas = null;

            for (int frameIndex = 0; frameIndex < frameLimit; frameIndex++)
            {
                FrameInfo frameInfo;
                try
                {
                    frameInfo = frameIndex == 0
                            ? firstFrameInfo
                            : readFrameInfo(reader, frameIndex);
                }
                catch (Exception ex)
                {
                    if (frameIndex == 0)
                    {
                        throw ex;
                    }

                    log.warn("Stopping GIF decode after frame {} of {} failed: {}",
                            frameIndex, gifFile.getAbsolutePath(), ex.toString());
                    break;
                }

                applyPreviousDisposal(
                        canvas,
                        previousFrameInfo,
                        previousDisposalMethod,
                        previousCanvas
                );

                validateFrameBounds(frameInfo, canvasWidth, canvasHeight, frameIndex);

                long framePixels = (long) frameInfo.width * frameInfo.height;
                decodedPixelBudget += framePixels;
                if (decodedPixelBudget > MAX_TOTAL_FRAME_PIXELS)
                {
                    log.warn("Stopping GIF decode at frame {} because the decoded pixel budget "
                                    + "was exceeded: {}",
                            frameIndex, gifFile.getAbsolutePath());
                    break;
                }

                BufferedImage frame;
                try
                {
                    frame = reader.read(frameIndex);
                }
                catch (Exception ex)
                {
                    if (frameIndex == 0)
                    {
                        throw ex;
                    }

                    log.warn("Stopping GIF decode after frame {} of {} failed: {}",
                            frameIndex, gifFile.getAbsolutePath(), ex.toString());
                    break;
                }

                if (frame == null)
                {
                    if (frameIndex == 0)
                    {
                        throw new IllegalStateException(
                                "GIF reader returned no image for first frame: "
                                        + gifFile.getAbsolutePath()
                        );
                    }

                    log.warn("Stopping GIF decode at frame {} because the reader returned no image: {}",
                            frameIndex, gifFile.getAbsolutePath());
                    break;
                }

                if (frame.getWidth() != frameInfo.width || frame.getHeight() != frameInfo.height)
                {
                    throw new IllegalStateException(
                            "GIF frame dimensions do not match frame metadata at index "
                                    + frameIndex + ": " + gifFile.getAbsolutePath()
                    );
                }

                BufferedImage restoreCanvas = null;
                if ("restoreToPrevious".equals(frameInfo.disposalMethod))
                {
                    restoreCanvas = copyImage(canvas);
                }

                Graphics2D graphics = canvas.createGraphics();
                try
                {
                    graphics.setComposite(AlphaComposite.SrcOver);
                    graphics.drawImage(frame, frameInfo.left, frameInfo.top, null);
                }
                finally
                {
                    graphics.dispose();
                }

                BufferedImage scaled = scaleTo(canvas, targetSize, targetSize);
                framesTiles.add(splitImage(scaled, rows, cols));

                int delayMs = frameInfo.delayMs > 0
                        ? frameInfo.delayMs
                        : DEFAULT_GIF_FRAME_DELAY_MS;
                frameDurations.add(delayMs);

                previousFrameInfo = frameInfo;
                previousDisposalMethod = frameInfo.disposalMethod;
                previousCanvas = restoreCanvas;
            }

            if (framesTiles.isEmpty())
            {
                return new Animation(new BufferedImage[0][], new int[0], 0);
            }

            if (reportedFrameCount > framesTiles.size())
            {
                log.warn("GIF decoding stopped after {} of {} reported frames: {}",
                        framesTiles.size(), reportedFrameCount, gifFile.getAbsolutePath());
            }
            else if (reportedFrameCount < 0 && framesTiles.size() == frameLimit
                    && frameLimit == MAX_FRAME_COUNT)
            {
                log.warn("GIF reached the maximum supported frame count of {}: {}",
                        MAX_FRAME_COUNT, gifFile.getAbsolutePath());
            }

            BufferedImage[][] decodedFrames = framesTiles.toArray(new BufferedImage[0][]);
            int[] durations = new int[frameDurations.size()];
            int totalDuration = 0;

            for (int i = 0; i < frameDurations.size(); i++)
            {
                durations[i] = frameDurations.get(i);
                totalDuration += durations[i];
            }

            return new Animation(decodedFrames, durations, totalDuration);
        }
        finally
        {
            reader.dispose();
        }
    }

    private static void applyPreviousDisposal(
            BufferedImage canvas,
            FrameInfo previousFrame,
            String disposalMethod,
            BufferedImage previousCanvas)
    {
        if (previousFrame == null)
        {
            return;
        }

        if ("restoreToBackgroundColor".equals(disposalMethod))
        {
            Graphics2D graphics = canvas.createGraphics();
            try
            {
                graphics.setComposite(AlphaComposite.Clear);
                graphics.fillRect(
                        previousFrame.left,
                        previousFrame.top,
                        previousFrame.width,
                        previousFrame.height
                );
            }
            finally
            {
                graphics.dispose();
            }
        }
        else if ("restoreToPrevious".equals(disposalMethod) && previousCanvas != null)
        {
            Graphics2D graphics = canvas.createGraphics();
            try
            {
                graphics.setComposite(AlphaComposite.Src);
                graphics.drawImage(previousCanvas, 0, 0, null);
            }
            finally
            {
                graphics.dispose();
            }
        }
    }

    private static FrameInfo readFrameInfo(ImageReader reader, int frameIndex) throws Exception
    {
        int width = reader.getWidth(frameIndex);
        int height = reader.getHeight(frameIndex);
        validateDimensions(width, height, "GIF frame " + frameIndex);

        IIOMetadata metadata = reader.getImageMetadata(frameIndex);
        Node root = metadata == null
                ? null
                : metadata.getAsTree(metadata.getNativeMetadataFormatName());

        Node descriptor = findChild(root, "ImageDescriptor");
        Node control = findChild(root, "GraphicControlExtension");

        int left = getIntAttribute(descriptor, "imageLeft", 0);
        int top = getIntAttribute(descriptor, "imageTop", 0);
        int imageWidth = getIntAttribute(descriptor, "imageWidth", width);
        int imageHeight = getIntAttribute(descriptor, "imageHeight", height);
        int delayHundredths = getIntAttribute(control, "delayTime", 0);
        String disposalMethod = getStringAttribute(control, "disposalMethod", "none");

        if (imageWidth != width || imageHeight != height)
        {
            throw new IllegalArgumentException(
                    "GIF frame metadata dimensions do not match reader dimensions at index "
                            + frameIndex
            );
        }

        return new FrameInfo(
                left,
                top,
                width,
                height,
                delayHundredths * GIF_DELAY_UNIT_MS,
                disposalMethod
        );
    }

    private static int[] readLogicalScreenSize(IIOMetadata metadata)
    {
        if (metadata == null)
        {
            return new int[]{0, 0};
        }

        try
        {
            Node root = metadata.getAsTree(metadata.getNativeMetadataFormatName());
            Node descriptor = findChild(root, "LogicalScreenDescriptor");
            return new int[]{
                    getIntAttribute(descriptor, "logicalScreenWidth", 0),
                    getIntAttribute(descriptor, "logicalScreenHeight", 0)
            };
        }
        catch (Exception ex)
        {
            log.debug("Could not read GIF logical screen dimensions: {}", ex.toString());
            return new int[]{0, 0};
        }
    }

    private static Node findChild(Node parent, String name)
    {
        if (parent == null)
        {
            return null;
        }

        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++)
        {
            Node child = children.item(i);
            if (child != null && name.equals(child.getNodeName()))
            {
                return child;
            }
        }
        return null;
    }

    private static int getIntAttribute(Node node, String name, int defaultValue)
    {
        String value = getStringAttribute(node, name, null);
        if (value == null)
        {
            return defaultValue;
        }

        try
        {
            return Integer.parseInt(value);
        }
        catch (NumberFormatException ex)
        {
            return defaultValue;
        }
    }

    private static String getStringAttribute(Node node, String name, String defaultValue)
    {
        if (node == null)
        {
            return defaultValue;
        }

        NamedNodeMap attributes = node.getAttributes();
        if (attributes == null)
        {
            return defaultValue;
        }

        Node attribute = attributes.getNamedItem(name);
        return attribute == null ? defaultValue : attribute.getNodeValue();
    }

    private static void validateFrameBounds(
            FrameInfo frame,
            int canvasWidth,
            int canvasHeight,
            int frameIndex)
    {
        long right = (long) frame.left + frame.width;
        long bottom = (long) frame.top + frame.height;

        if (frame.left < 0 || frame.top < 0
                || right > canvasWidth || bottom > canvasHeight)
        {
            throw new IllegalArgumentException(
                    "GIF frame " + frameIndex + " exceeds logical screen bounds"
            );
        }
    }

    private static void validateDimensions(int width, int height, String description)
    {
        if (width <= 0 || height <= 0)
        {
            throw new IllegalArgumentException(description + " dimensions must be positive");
        }

        if ((long) width * height > MAX_CANVAS_PIXELS)
        {
            throw new IllegalArgumentException(
                    description + " exceeds maximum pixel count of " + MAX_CANVAS_PIXELS
            );
        }
    }

    private static BufferedImage copyImage(BufferedImage source)
    {
        BufferedImage copy = new BufferedImage(
                source.getWidth(),
                source.getHeight(),
                BufferedImage.TYPE_INT_ARGB
        );

        Graphics2D graphics = copy.createGraphics();
        try
        {
            graphics.setComposite(AlphaComposite.Src);
            graphics.drawImage(source, 0, 0, null);
        }
        finally
        {
            graphics.dispose();
        }

        return copy;
    }

    /**
     * Compute the current frame index given per-frame durations and a looping total duration.
     */
    public static int computeFrameIndex(
            int[] frameDurationsMs,
            int totalDurationMs,
            long startTimeMs,
            long nowTimeMs)
    {
        if (frameDurationsMs == null || frameDurationsMs.length == 0 || totalDurationMs <= 0)
        {
            return 0;
        }

        int elapsed = (int) ((nowTimeMs - startTimeMs) % totalDurationMs);
        if (elapsed < 0)
        {
            elapsed = 0;
        }

        int accumulated = 0;
        for (int i = 0; i < frameDurationsMs.length; i++)
        {
            accumulated += frameDurationsMs[i];
            if (elapsed < accumulated)
            {
                return i;
            }
        }

        return frameDurationsMs.length - 1;
    }

    /**
     * Extract per-frame delay from GIF metadata.
     *
     * Typical metadata tree:
     * - "javax_imageio_gif_image_1.0"
     *   - "GraphicControlExtension" with attribute "delayTime" (hundredths of seconds)
     */
    public static int extractGifDelayMs(IIOMetadata metadata)
    {
        if (metadata == null)
        {
            return 0;
        }

        try
        {
            String format = metadata.getNativeMetadataFormatName();
            if (format == null)
            {
                format = "javax_imageio_gif_image_1.0";
            }

            Node root = metadata.getAsTree(format);
            Node control = findChild(root, "GraphicControlExtension");
            int hundredths = getIntAttribute(control, "delayTime", 0);
            return hundredths * GIF_DELAY_UNIT_MS;
        }
        catch (Exception ex)
        {
            log.debug("Could not read GIF frame delay: {}", ex.toString());
            return 0;
        }
    }

    /**
     * Scale an image to WxH using bilinear interpolation.
     */
    public static BufferedImage scaleTo(BufferedImage src, int width, int height)
    {
        if (src == null)
        {
            throw new IllegalArgumentException("Source image must not be null");
        }
        if (width <= 0 || height <= 0)
        {
            throw new IllegalArgumentException("Target dimensions must be positive");
        }

        BufferedImage dst = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = dst.createGraphics();
        try
        {
            graphics.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR
            );
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.drawImage(src, 0, 0, width, height, null);
        }
        finally
        {
            graphics.dispose();
        }

        return dst;
    }

    /**
     * Split an image into rows x cols tiles. Uneven dimensions are distributed
     * across tiles so the complete source image is covered.
     */
    public static BufferedImage[] splitImage(BufferedImage image, int rows, int cols)
    {
        if (image == null)
        {
            throw new IllegalArgumentException("Image must not be null");
        }
        if (rows <= 0 || cols <= 0 || image.getWidth() < cols || image.getHeight() < rows)
        {
            throw new IllegalArgumentException(
                    "Tile grid must be positive and each tile must contain at least one pixel"
            );
        }

        BufferedImage[] tiles = new BufferedImage[rows * cols];
        int index = 0;

        for (int row = 0; row < rows; row++)
        {
            int y0 = row * image.getHeight() / rows;
            int y1 = (row + 1) * image.getHeight() / rows;

            for (int col = 0; col < cols; col++)
            {
                int x0 = col * image.getWidth() / cols;
                int x1 = (col + 1) * image.getWidth() / cols;

                tiles[index++] = image.getSubimage(x0, y0, x1 - x0, y1 - y0);
            }
        }

        return tiles;
    }

    private static final class FrameInfo
    {
        private final int left;
        private final int top;
        private final int width;
        private final int height;
        private final int delayMs;
        private final String disposalMethod;

        private FrameInfo(
                int left,
                int top,
                int width,
                int height,
                int delayMs,
                String disposalMethod)
        {
            this.left = left;
            this.top = top;
            this.width = width;
            this.height = height;
            this.delayMs = delayMs;
            this.disposalMethod = disposalMethod;
        }
    }
}