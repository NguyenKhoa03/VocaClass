package vn.vocaclass.server;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Child-process TCP probe used by TcpServerConcurrencyTest. */
public final class TcpClientProbeMain {
    private TcpClientProbeMain() { }
    public static void main(String[] args) throws Exception {
        try (Socket socket = new Socket("127.0.0.1", Integer.parseInt(args[0]))) {
            socket.setSoTimeout(5000);
            BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
            BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            writer.write("{\"type\":\"REQUEST\",\"requestId\":\"" + UUID.randomUUID() + "\",\"action\":\"PING\",\"data\":{\"client\":\"" + args[1] + "\"},\"timestamp\":1}\n");
            writer.flush();
            String response = reader.readLine();
            if (response == null || !response.contains("\"success\":true")) throw new IllegalStateException("Server did not return success response.");
        }
    }
}
