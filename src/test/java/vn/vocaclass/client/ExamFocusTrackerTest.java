package vn.vocaclass.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ExamFocusTrackerTest {
    @Test
    void ignoresFocusEpisodeShorterThanThreshold() {
        ExamFocusTracker tracker = new ExamFocusTracker();
        tracker.beginEpisode(1_000_000_000L, ExamFocusTracker.Signal.FOCUS_LOST);
        assertNull(tracker.endEpisode(3_999_000_000L));
        assertFalse(tracker.isEpisodeActive());
    }

    @Test
    void recordsOneCombinedViolationWhenWindowReturnsAfterThreshold() {
        ExamFocusTracker tracker = new ExamFocusTracker();
        tracker.beginEpisode(1_000_000_000L, ExamFocusTracker.Signal.FOCUS_LOST);
        tracker.beginEpisode(1_100_000_000L, ExamFocusTracker.Signal.WINDOW_MINIMIZED);

        ExamFocusTracker.Violation violation = tracker.endEpisode(4_000_000_000L);
        assertNotNull(violation);
        assertEquals(3_000L, violation.durationMillis());
        assertEquals("FOCUS_LOST+WINDOW_MINIMIZED", violation.type());
        assertNull(tracker.endEpisode(5_000_000_000L));
    }

    @Test
    void separatelyCompletedEpisodesCountSeparately() {
        ExamFocusTracker tracker = new ExamFocusTracker(10);
        tracker.beginEpisode(0, ExamFocusTracker.Signal.FOCUS_LOST);
        assertNotNull(tracker.endEpisode(10_000_000L));
        tracker.beginEpisode(20_000_000L, ExamFocusTracker.Signal.FOCUS_LOST);
        assertNotNull(tracker.endEpisode(30_000_000L));
    }
}
