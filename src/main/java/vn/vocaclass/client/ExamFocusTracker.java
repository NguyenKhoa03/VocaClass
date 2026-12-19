package vn.vocaclass.client;

import java.util.EnumSet;
import java.util.StringJoiner;

/** Tracks one continuous episode away from the exam window without duplicate counting. */
public final class ExamFocusTracker {
    public static final long DEFAULT_THRESHOLD_MILLIS = 3_000;

    public enum Signal { FOCUS_LOST, WINDOW_MINIMIZED, FULLSCREEN_EXITED }

    public record Violation(String type, long durationMillis) { }

    private final long thresholdNanos;
    private final EnumSet<Signal> signals = EnumSet.noneOf(Signal.class);
    private long episodeStartedAtNanos = -1;

    public ExamFocusTracker() { this(DEFAULT_THRESHOLD_MILLIS); }

    public ExamFocusTracker(long thresholdMillis) {
        if (thresholdMillis < 1) throw new IllegalArgumentException("Threshold must be positive.");
        this.thresholdNanos = Math.multiplyExact(thresholdMillis, 1_000_000L);
    }

    public synchronized void beginEpisode(long nowNanos, Signal signal) {
        if (episodeStartedAtNanos < 0) episodeStartedAtNanos = nowNanos;
        if (signal != null) signals.add(signal);
    }

    public synchronized void addSignal(Signal signal) {
        if (episodeStartedAtNanos >= 0 && signal != null) signals.add(signal);
    }

    /** Completes and clears an episode. Short focus changes are intentionally ignored. */
    public synchronized Violation endEpisode(long nowNanos) {
        if (episodeStartedAtNanos < 0) return null;
        long elapsed = Math.max(0, nowNanos - episodeStartedAtNanos);
        EnumSet<Signal> observed = signals.clone();
        episodeStartedAtNanos = -1;
        signals.clear();
        if (elapsed < thresholdNanos) return null;
        if (observed.isEmpty()) observed.add(Signal.FOCUS_LOST);
        StringJoiner type = new StringJoiner("+");
        observed.stream().sorted().forEach(signal -> type.add(signal.name()));
        return new Violation(type.toString(), elapsed / 1_000_000L);
    }

    public synchronized boolean isEpisodeActive() { return episodeStartedAtNanos >= 0; }
}
