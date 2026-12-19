package vn.vocaclass.server;

import vn.vocaclass.server.dao.ExamDao;

import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Enforces saved exam deadlines while the TCP server is running, independent of the Admin window. */
public final class ExamExpiryMonitor implements AutoCloseable {
    private final TcpServer server;
    private final ConnectionRegistry connections;
    private final ExamDao exams;
    private final java.util.concurrent.atomic.AtomicBoolean started = new java.util.concurrent.atomic.AtomicBoolean();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "vocaclass-exam-expiry");
        thread.setDaemon(true);
        return thread;
    });

    public ExamExpiryMonitor(TcpServer server, ConnectionRegistry connections, ExamDao exams) {
        this.server = server;
        this.connections = connections;
        this.exams = exams;
    }

    public void start() {
        if (started.compareAndSet(false, true)) scheduler.scheduleWithFixedDelay(this::expire, 1, 1, TimeUnit.SECONDS);
    }

    private void expire() {
        if (!server.isRunning()) return;
        try {
            java.util.List<Long> expired = exams.closeExpired();
            for (long examId : expired) {
                Map<String, Object> result = exams.completedResults(examId);
                Object roomId = result.get("roomId");
                if (roomId instanceof Number number && number.longValue() > 0) {
                    connections.broadcastRoom(number.longValue(), "EXAM_RESULTS", result);
                    connections.broadcastAll("ROOMS_CHANGED", Map.of("roomId", number.longValue()));
                }
            }
            if (!expired.isEmpty()) connections.notifySupervisionChanged();
        } catch (Exception exception) {
            System.err.println("Exam deadline check failed: " + exception.getClass().getSimpleName());
        }
    }

    @Override public void close() {
        scheduler.shutdownNow();
    }
}
