package vn.vocaclass.server;

import org.junit.jupiter.api.Test;
import vn.vocaclass.common.Protocol;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class TcpServerConcurrencyTest {
    @Test
    void servesIndependentConcurrentSocketsAndTracksActualEndpoints() throws Exception {
        ConnectionRegistry registry = new ConnectionRegistry();
        TcpServer server = new TcpServer(12, registry, (peer, request) ->
                Protocol.success(request.requestId(), "ok", Map.of("client", request.data().get("client").getAsString())));
        server.start(0);
        int count = 6;
        CountDownLatch ready = new CountDownLatch(count);
        CountDownLatch go = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(count);
        List<java.util.concurrent.Future<String>> results = new ArrayList<>();
        try {
            for (int i = 0; i < count; i++) {
                final int client = i;
                results.add(executor.submit(() -> {
                    try (Socket socket = new Socket("127.0.0.1", server.listeningPort())) {
                        socket.setSoTimeout(5000);
                        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
                        BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                        String id = UUID.randomUUID().toString();
                        String json = "{\"type\":\"REQUEST\",\"requestId\":\"" + id + "\",\"action\":\"PING\",\"data\":{\"client\":\"" + client + "\"},\"timestamp\":1}";
                        ready.countDown(); go.await(3, TimeUnit.SECONDS);
                        // Deliberately split one JSON frame over multiple TCP writes.
                        writer.write(json.substring(0, json.length() / 2)); writer.flush();
                        Thread.sleep(5);
                        writer.write(json.substring(json.length() / 2)); writer.newLine(); writer.flush();
                        return reader.readLine();
                    }
                }));
            }
            assertTrue(ready.await(3, TimeUnit.SECONDS));
            go.countDown();
            for (var result : results) {
                String line = result.get(6, TimeUnit.SECONDS);
                assertTrue(line.contains("\"success\":true"));
            }
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
            while (registry.connectedCount() != 0 && System.nanoTime() < deadline) Thread.sleep(10);
            assertEquals(0, registry.connectedCount());
            assertTrue(registry.snapshot().stream().filter(s -> "DISCONNECTED".equals(s.state())).count() >= count);
            assertTrue(registry.snapshot().stream().allMatch(s -> "127.0.0.1".equals(s.remoteIp()) && s.remotePort() > 0));

            // Also run independent JVM clients (the same model as opening several VS Code Client runs).
            String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
            List<Process> processes = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                processes.add(new ProcessBuilder(javaExecutable(), "-cp", classpath,
                        TcpClientProbeMain.class.getName(), Integer.toString(server.listeningPort()), "process-" + i)
                        .redirectErrorStream(true).start());
            }
            for (Process process : processes) {
                assertTrue(process.waitFor(10, TimeUnit.SECONDS), "Client JVM should return promptly");
                assertEquals(0, process.exitValue());
            }
        } finally {
            executor.shutdownNow();
            server.close();
        }
    }

    private static String javaExecutable() {
        String executable = System.getProperty("os.name", "").toLowerCase().contains("win") ? "java.exe" : "java";
        return java.nio.file.Path.of(System.getProperty("java.home"), "bin", executable).toString();
    }
}
