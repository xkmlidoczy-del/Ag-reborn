package cn.aca.ultraman.client;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.SOFTLoopback;

/**
 * QA-only OpenAL Soft ALC_SOFT_loopback audio capture synced deterministically per video frame.
 * Inactive in normal gameplay unless `-Dacaultraman.qa=true` (and captureAudio != false).
 */
public final class UltraAvAudio {
    public static final int RATE = 48000;
    public static final boolean ENABLED =
            Boolean.getBoolean("acaultraman.qa") && !"false".equals(System.getProperty("acaultraman.qa.captureAudio"));

    private static final org.slf4j.Logger LOGGER = LogUtils.getLogger();
    private static final ByteBuffer CHUNK =
            BufferUtils.createByteBuffer(4800 * 8).order(ByteOrder.LITTLE_ENDIAN);

    private static long device;
    private static FileChannel pcm;
    private static long writtenSamples;

    private UltraAvAudio() {}

    public static synchronized void attach(long loopbackDevice) {
        device = loopbackDevice;
        LOGGER.info("[ACA-ULTRAMAN-AV] OpenAL loopback attached device={} rate={}Hz stereo=float32", device, RATE);
    }

    public static synchronized void detach() {
        stopCapture();
        device = 0L;
    }

    public static boolean isAvailable() {
        return ENABLED && device != 0L;
    }

    public static synchronized void startCapture(Path pcmFile) throws IOException {
        if (!isAvailable()) return;
        stopCapture();
        // Drain any idle pre-roll samples before opening the synchronized stream
        pumpSamples(RATE / 20, false);
        Files.createDirectories(pcmFile.getParent());
        Files.deleteIfExists(pcmFile);
        pcm = FileChannel.open(pcmFile, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        writtenSamples = 0L;
    }

    public static synchronized void pumpFrameSamples(int fps) {
        if (!isAvailable()) return;
        int samplesPerFrame = Math.max(1, RATE / Math.max(1, fps));
        pumpSamples(samplesPerFrame, pcm != null);
    }

    public static synchronized void pumpIdleTick() {
        if (!isAvailable() || pcm != null) return;
        pumpSamples(RATE / 20, false);
    }

    public static synchronized long stopCapture() {
        long total = writtenSamples;
        if (pcm != null) {
            try {
                pcm.close();
            } catch (IOException ignored) {}
            pcm = null;
        }
        return total;
    }

    private static void pumpSamples(int count, boolean writeToFile) {
        int remaining = count;
        while (remaining > 0) {
            int n = Math.min(4800, remaining);
            CHUNK.clear();
            CHUNK.limit(n * 8);
            SOFTLoopback.alcRenderSamplesSOFT(device, CHUNK.asFloatBuffer(), n);
            if (writeToFile && pcm != null) {
                try {
                    while (CHUNK.hasRemaining()) {
                        pcm.write(CHUNK);
                    }
                    writtenSamples += n;
                } catch (IOException ex) {
                    throw new IllegalStateException("Failed writing OpenAL loopback PCM", ex);
                }
            }
            remaining -= n;
        }
    }
}
