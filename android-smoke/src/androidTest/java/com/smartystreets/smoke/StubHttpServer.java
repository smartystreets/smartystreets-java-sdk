package com.smartystreets.smoke;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * A very small HTTP/1.1 server on 127.0.0.1 with an ephemeral port. It answers each
 * connection with the next queued response and then closes the connection.
 * We do not use MockWebServer, because it would add a second OkHttp artifact next to
 * the SDK's okhttp-jvm dependency.
 */
final class StubHttpServer implements Closeable {

    static final class RecordedRequest {
        final String method;
        final String target;
        final Map<String, String> headers;
        final byte[] body;

        RecordedRequest(String method, String target, Map<String, String> headers, byte[] body) {
            this.method = method;
            this.target = target;
            this.headers = headers;
            this.body = body;
        }

        String bodyAsString() {
            return new String(body, StandardCharsets.UTF_8);
        }
    }

    private static final class StubResponse {
        final int status;
        final byte[] body;

        StubResponse(int status, String body) {
            this.status = status;
            this.body = body.getBytes(StandardCharsets.UTF_8);
        }
    }

    private final ServerSocket serverSocket;
    private final Thread acceptThread;
    private final BlockingQueue<StubResponse> responses = new LinkedBlockingQueue<>();
    private final BlockingQueue<RecordedRequest> requests = new LinkedBlockingQueue<>();
    private volatile boolean closed;

    StubHttpServer() throws IOException {
        serverSocket = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
        acceptThread = new Thread(this::acceptLoop, "StubHttpServer");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    String url(String path) {
        return "http://127.0.0.1:" + serverSocket.getLocalPort() + path;
    }

    void enqueue(int status, String jsonBody) {
        responses.add(new StubResponse(status, jsonBody));
    }

    RecordedRequest takeRequest() throws InterruptedException {
        RecordedRequest request = requests.poll(10, TimeUnit.SECONDS);
        if (request == null)
            throw new AssertionError("No request reached the stub server");
        return request;
    }

    private void acceptLoop() {
        while (!closed) {
            try (Socket socket = serverSocket.accept()) {
                socket.setSoTimeout(10_000);
                handle(socket);
            } catch (SocketException e) {
                if (closed)
                    return;
            } catch (IOException ignored) {
                // Try the next connection.
            }
        }
    }

    private void handle(Socket socket) throws IOException {
        InputStream in = socket.getInputStream();

        String requestLine = readLine(in);
        if (requestLine == null || requestLine.isEmpty())
            return;
        String[] parts = requestLine.split(" ");
        String method = parts[0];
        String target = parts.length > 1 ? parts[1] : "";

        Map<String, String> headers = new LinkedHashMap<>();
        String line;
        while ((line = readLine(in)) != null && !line.isEmpty()) {
            int colon = line.indexOf(':');
            if (colon > 0)
                headers.put(line.substring(0, colon).trim().toLowerCase(Locale.ROOT), line.substring(colon + 1).trim());
        }

        byte[] body = new byte[0];
        String contentLength = headers.get("content-length");
        if (contentLength != null) {
            body = readFully(in, Integer.parseInt(contentLength));
        }

        requests.add(new RecordedRequest(method, target, headers, body));

        StubResponse response = responses.poll();
        if (response == null)
            response = new StubResponse(500, "{\"errors\":[{\"message\":\"No stub response queued.\"}]}");

        String head = "HTTP/1.1 " + response.status + " " + reason(response.status) + "\r\n"
                + "Content-Type: application/json\r\n"
                + "Content-Length: " + response.body.length + "\r\n"
                + "Connection: close\r\n"
                + "\r\n";
        OutputStream out = socket.getOutputStream();
        out.write(head.getBytes(StandardCharsets.US_ASCII));
        out.write(response.body);
        out.flush();
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n')
                break;
            if (b != '\r')
                buffer.write(b);
        }
        if (b == -1 && buffer.size() == 0)
            return null;
        return new String(buffer.toByteArray(), StandardCharsets.ISO_8859_1);
    }

    private static byte[] readFully(InputStream in, int length) throws IOException {
        byte[] data = new byte[length];
        int offset = 0;
        while (offset < length) {
            int read = in.read(data, offset, length - offset);
            if (read == -1)
                throw new IOException("Request body ended early");
            offset += read;
        }
        return data;
    }

    private static String reason(int status) {
        switch (status) {
            case 200:
                return "OK";
            case 401:
                return "Unauthorized";
            default:
                return "Status";
        }
    }

    @Override
    public void close() throws IOException {
        closed = true;
        serverSocket.close();
        try {
            acceptThread.join(2_000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
