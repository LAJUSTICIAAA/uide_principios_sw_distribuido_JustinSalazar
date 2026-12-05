package tcp;

import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

public class AudioPlayer {

    private static final int SILENCE_THRESHOLD = 320;
    private static final double MAX_SILENCE_SKIP_SEC = 3.5;

    private final Path audDir;
    private final Map<String, byte[]> cache = new ConcurrentHashMap<>();
    private final AtomicBoolean muted = new AtomicBoolean(false);

    private final AtomicLong sfxToken = new AtomicLong(0);
    private final Object sfxLineLock = new Object();
    private SourceDataLine activeSfxLine;

    private final AtomicLong loopToken = new AtomicLong(0);
    private final Object loopLineLock = new Object();
    private SourceDataLine activeLoopLine;
    private volatile String activeLoopFile;

    public AudioPlayer() {
        this.audDir = CharacterCatalog.resolveAssetDir("aud");
        preloadAllAsync();
    }

    private void preloadAllAsync() {
        Thread loader = new Thread(() -> {
            if (!Files.isDirectory(audDir)) {
                return;
            }
            try (Stream<Path> files = Files.list(audDir)) {
                files.filter(Files::isRegularFile).forEach(p -> {
                    String name = p.getFileName().toString();
                    if (name.toLowerCase(Locale.ROOT).endsWith(".mp3")) {
                        try {
                            cache.put(name, Files.readAllBytes(p));
                        } catch (Exception ignored) {
                        }
                    }
                });
            } catch (Exception ignored) {
            }
        }, "audio-preloader");
        loader.setDaemon(true);
        loader.start();
    }

    public boolean isMuted() {
        return muted.get();
    }

    public void setMuted(boolean mute) {
        muted.set(mute);
        if (mute) {
            stop();
            pauseLoopLineOnly();
        } else {
            String resumeFile = activeLoopFile;
            if (resumeFile != null) {
                launchLoopWorker(resumeFile);
            }
        }
    }

    public void stop() {
        sfxToken.incrementAndGet();
        closeLine(sfxLineLock, true);
    }

    public void stopLoop() {
        activeLoopFile = null;
        loopToken.incrementAndGet();
        closeLine(loopLineLock, false);
    }

    public void stopAll() {
        stop();
        stopLoop();
    }

    public void startLoop(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return;
        }
        if (fileName.equals(activeLoopFile) && activeLoopLine != null) {
            return;
        }
        activeLoopFile = fileName;
        if (!muted.get()) {
            launchLoopWorker(fileName);
        }
    }

    private void pauseLoopLineOnly() {
        loopToken.incrementAndGet();
        closeLine(loopLineLock, false);
    }

    private void launchLoopWorker(String fileName) {
        long myToken = loopToken.incrementAndGet();
        closeLine(loopLineLock, false);

        Thread worker = new Thread(() -> {
            while (loopToken.get() == myToken && !muted.get() && fileName.equals(activeLoopFile)) {
                boolean ok = playMp3Trimmed(fileName, myToken, loopToken, loopLineLock, false, 0.72f);
                if (!ok) {
                    break;
                }
            }
        }, "trivia-loop-" + myToken);
        worker.setDaemon(true);
        worker.start();
    }

    public void play(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return;
        }
        playSequence((Runnable) null, fileName);
    }

    public void playSequence(String... fileNames) {
        playSequence((Runnable) null, fileNames);
    }

    public void playSequence(Runnable onComplete, String... fileNames) {
        if (fileNames == null || fileNames.length == 0) {
            return;
        }
        long myToken = sfxToken.incrementAndGet();
        closeLine(sfxLineLock, true);

        if (muted.get()) {
            if (onComplete != null) {
                onComplete.run();
            }
            return;
        }

        Thread worker = new Thread(() -> {
            try {
                for (String fileName : fileNames) {
                    if (fileName == null || fileName.isBlank()) {
                        continue;
                    }
                    if (sfxToken.get() != myToken || muted.get()) {
                        break;
                    }
                    playMp3Trimmed(fileName, myToken, sfxToken, sfxLineLock, true, 1.0f);
                }
            } finally {
                if (onComplete != null && sfxToken.get() == myToken) {
                    onComplete.run();
                }
            }
        }, "trivia-audio-" + myToken);
        worker.setDaemon(true);
        worker.start();
    }

    // Decodifica desde memoria saltando el silencio inicial para respuesta inmediata.
    private boolean playMp3Trimmed(
            String fileName,
            long myToken,
            AtomicLong tokenRef,
            Object lock,
            boolean isSfx,
            float gain
    ) {
        byte[] mp3Bytes = loadBytes(fileName);
        if (mp3Bytes == null) {
            return false;
        }

        Bitstream bitstream = null;
        SourceDataLine line = null;
        try {
            bitstream = new Bitstream(new ByteArrayInputStream(mp3Bytes));
            Decoder decoder = new Decoder();
            byte[] pcmBuf = new byte[8192];
            boolean audioStarted = false;
            long skippedSamples = 0;

            Header frameHeader;
            while (tokenRef.get() == myToken && !muted.get()
                    && (frameHeader = bitstream.readFrame()) != null) {
                SampleBuffer output = (SampleBuffer) decoder.decodeFrame(frameHeader, bitstream);
                short[] samples = output.getBuffer();
                int len = output.getBufferLength();

                if (line == null) {
                    AudioFormat fmt = new AudioFormat(
                            output.getSampleFrequency(),
                            16,
                            output.getChannelCount(),
                            true,
                            false
                    );
                    DataLine.Info info = new DataLine.Info(SourceDataLine.class, fmt);
                    line = (SourceDataLine) AudioSystem.getLine(info);
                    line.open(fmt, 16384);
                    synchronized (lock) {
                        if (tokenRef.get() != myToken || muted.get()) {
                            line.close();
                            return false;
                        }
                        if (isSfx) {
                            activeSfxLine = line;
                        } else {
                            activeLoopLine = line;
                        }
                    }
                    line.start();
                }

                int startIdx = 0;
                if (!audioStarted) {
                    long maxSkip = (long) (output.getSampleFrequency() * output.getChannelCount() * MAX_SILENCE_SKIP_SEC);
                    while (startIdx < len && skippedSamples < maxSkip
                            && Math.abs(samples[startIdx]) < SILENCE_THRESHOLD) {
                        startIdx++;
                        skippedSamples++;
                    }
                    if (startIdx < len) {
                        audioStarted = true;
                    } else {
                        bitstream.closeFrame();
                        continue;
                    }
                }

                int count = len - startIdx;
                int byteCount = count * 2;
                if (pcmBuf.length < byteCount) {
                    pcmBuf = new byte[byteCount];
                }
                int bi = 0;
                for (int i = startIdx; i < len; i++) {
                    int scaled = gain < 0.999f ? Math.round(samples[i] * gain) : samples[i];
                    if (scaled > Short.MAX_VALUE) {
                        scaled = Short.MAX_VALUE;
                    } else if (scaled < Short.MIN_VALUE) {
                        scaled = Short.MIN_VALUE;
                    }
                    pcmBuf[bi++] = (byte) (scaled & 0xFF);
                    pcmBuf[bi++] = (byte) ((scaled >>> 8) & 0xFF);
                }

                if (tokenRef.get() == myToken && !muted.get()) {
                    line.write(pcmBuf, 0, byteCount);
                }
                bitstream.closeFrame();
            }

            if (line != null && tokenRef.get() == myToken && !muted.get()) {
                line.drain();
            }
            return true;
        } catch (Exception e) {
            if (tokenRef.get() == myToken) {
                System.err.println("[Audio] Error reproduciendo " + fileName + ": " + e.getMessage());
            }
            return false;
        } finally {
            if (bitstream != null) {
                try {
                    bitstream.close();
                } catch (Exception ignored) {
                }
            }
            if (line != null) {
                synchronized (lock) {
                    if (isSfx && activeSfxLine == line) {
                        activeSfxLine = null;
                    } else if (!isSfx && activeLoopLine == line) {
                        activeLoopLine = null;
                    }
                }
                try {
                    line.stop();
                    line.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private byte[] loadBytes(String fileName) {
        byte[] cached = cache.get(fileName);
        if (cached != null) {
            return cached;
        }
        Path file = audDir.resolve(fileName);
        if (!Files.exists(file)) {
            System.err.println("[Audio] Archivo no encontrado: " + file);
            return null;
        }
        try {
            byte[] data = Files.readAllBytes(file);
            cache.put(fileName, data);
            return data;
        } catch (Exception e) {
            System.err.println("[Audio] Error leyendo " + fileName + ": " + e.getMessage());
            return null;
        }
    }

    private void closeLine(Object lock, boolean isSfx) {
        synchronized (lock) {
            SourceDataLine target = isSfx ? activeSfxLine : activeLoopLine;
            if (target != null) {
                try {
                    target.stop();
                    target.flush();
                    target.close();
                } catch (Exception ignored) {
                }
                if (isSfx) {
                    activeSfxLine = null;
                } else {
                    activeLoopLine = null;
                }
            }
        }
    }
}
