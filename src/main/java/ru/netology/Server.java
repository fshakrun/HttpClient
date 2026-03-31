package ru.netology;

import org.apache.hc.core5.http.NameValuePair;
import org.apache.hc.core5.net.URLEncodedUtils;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

public class Server {

    private final Map<String, ConcurrentHashMap<String, Handler>> handlers = new ConcurrentHashMap<>();

    public void addHandler(String method, String path, Handler handler) {
        handlers
                .computeIfAbsent(method, k -> new ConcurrentHashMap<>())
                .put(path, handler);
    }

    public void listen(int port) {
        ExecutorService threadPool = Executors.newFixedThreadPool(64);

        try (ServerSocket serverSocket = new ServerSocket(port)) {
            while (!Thread.currentThread().isInterrupted()) {
                Socket socket = serverSocket.accept();
                threadPool.submit(() -> handleConnection(socket));
            }
        } catch (IOException e) {
            e.printStackTrace();
        } finally {
            threadPool.shutdown();
        }
    }

    private void handleConnection(Socket socket) {
        try (
                socket;
                BufferedReader in = new BufferedReader(
                        new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8)
                );
                BufferedOutputStream out = new BufferedOutputStream(socket.getOutputStream())
        ) {
            Request request = parseRequest(in);

            if (request == null) {
                sendResponse(out, "400 Bad Request", "text/plain",
                        "Bad Request".getBytes(StandardCharsets.UTF_8));
                return;
            }

            Handler handler = handlers
                    .getOrDefault(request.getMethod(), new ConcurrentHashMap<>())
                    .get(request.getPath()); // 🔥 только path без query

            if (handler != null) {
                handler.handle(request, out);
            } else {
                sendResponse(out, "404 Not Found", "text/plain",
                        "Not Found".getBytes(StandardCharsets.UTF_8));
            }

        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private Request parseRequest(BufferedReader in) throws IOException {
        String requestLine = in.readLine();
        if (requestLine == null || requestLine.isEmpty()) return null;

        String[] parts = requestLine.split(" ");
        if (parts.length < 2) return null;

        String method = parts[0];
        String fullPath = parts[1];

        URI uri;
        try {
            uri = new URI(fullPath);
        } catch (Exception e) {
            return null;
        }

        String path = uri.getPath(); // 🔥 без query

        // 🔥 парсим query
        Map<String, List<String>> queryParams = new HashMap<>();
        List<NameValuePair> params = URLEncodedUtils.parse(uri, StandardCharsets.UTF_8);

        for (NameValuePair param : params) {
            queryParams
                    .computeIfAbsent(param.getName(), k -> new ArrayList<>())
                    .add(param.getValue());
        }

        // headers
        Map<String, String> headers = new HashMap<>();
        String line;
        int contentLength = 0;

        while ((line = in.readLine()) != null && !line.isEmpty()) {
            String[] headerParts = line.split(":", 2);
            if (headerParts.length == 2) {
                String name = headerParts[0].trim();
                String value = headerParts[1].trim();
                headers.put(name, value);

                if ("Content-Length".equalsIgnoreCase(name)) {
                    try {
                        contentLength = Integer.parseInt(value);
                    } catch (NumberFormatException ignored) {}
                }
            }
        }

        String body = null;
        if (contentLength > 0) {
            char[] buf = new char[contentLength];
            int read = in.read(buf);
            body = new String(buf, 0, read);
        }

        return new Request(method, path, headers, body, queryParams);
    }

    private void sendResponse(BufferedOutputStream out,
                              String status,
                              String contentType,
                              byte[] body) throws IOException {

        PrintWriter pw = new PrintWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8), false);

        pw.printf("HTTP/1.1 %s\r\n", status);
        pw.printf("Content-Type: %s\r\n", contentType);
        pw.printf("Content-Length: %d\r\n", body.length);
        pw.print("\r\n");
        pw.flush();

        out.write(body);
        out.flush();
    }

    // =========================

    public interface Handler {
        void handle(Request request, BufferedOutputStream responseStream) throws IOException;
    }

    // =========================

    public static class Request {
        private final String method;
        private final String path;
        private final Map<String, String> headers;
        private final String body;
        private final Map<String, List<String>> queryParams;

        public Request(String method,
                       String path,
                       Map<String, String> headers,
                       String body,
                       Map<String, List<String>> queryParams) {
            this.method = method;
            this.path = path;
            this.headers = headers;
            this.body = body;
            this.queryParams = queryParams;
        }

        public String getMethod() {
            return method;
        }

        public String getPath() {
            return path;
        }

        public Map<String, String> getHeaders() {
            return headers;
        }

        public String getBody() {
            return body;
        }

        // 🔥 ВОТ ОНО (главное задание)

        public String getQueryParam(String name) {
            List<String> values = queryParams.get(name);
            return (values == null || values.isEmpty()) ? null : values.get(0);
        }

        public List<String> getQueryParams(String name) {
            return queryParams.getOrDefault(name, Collections.emptyList());
        }

        public Map<String, List<String>> getQueryParams() {
            return queryParams;
        }
    }
}