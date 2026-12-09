package com.agentgate.agentgate.support;

import com.agentgate.agentgate.common.Json;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** In-process downstream tool server (REST + MCP) for integration tests. */
public final class MockToolServer {

    private static MockToolServer instance;

    public final AtomicBoolean failing = new AtomicBoolean(false);
    public final List<String> received = new CopyOnWriteArrayList<>();
    private final HttpServer server;

    private MockToolServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", this::handle);
        server.start();
    }

    public static synchronized MockToolServer get() {
        if (instance == null) {
            try {
                instance = new MockToolServer();
            } catch (IOException exception) {
                throw new IllegalStateException(exception);
            }
        }
        return instance;
    }

    public String url(String path) {
        return "http://localhost:" + server.getAddress().getPort() + path;
    }

    private void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        received.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " " + body);
        if (path.startsWith("/customers/")) {
            String id = path.substring("/customers/".length());
            send(exchange, 200, Map.of("customerId", id, "email", "rahim@example.com",
                    "phone", "+8801712345678", "nid", "1990123456789"));
        } else if (path.equals("/refunds")) {
            if (failing.get()) {
                send(exchange, 503, Map.of("error", "down"));
            } else {
                send(exchange, 201, Map.of("refundId", "RF-1", "request", Json.readMap(body)));
            }
        } else if (path.equals("/messages")) {
            send(exchange, 201, Map.of("status", "SENT"));
        } else if (path.equals("/fail")) {
            send(exchange, failing.get() ? 503 : 200, Map.of("ok", !failing.get()));
        } else if (path.equals("/big")) {
            send(exchange, 200, Map.of("data", "x".repeat(50_000)));
        } else if (path.equals("/mcp")) {
            Map<String, Object> rpc = Json.readMap(body);
            if (rpc.get("id") == null) {
                send(exchange, 202, null);
            } else if ("initialize".equals(rpc.get("method"))) {
                exchange.getResponseHeaders().add("Mcp-Session-Id", "s-1");
                send(exchange, 200, Map.of("jsonrpc", "2.0", "id", rpc.get("id"),
                        "result", Map.of("protocolVersion", "2025-06-18", "capabilities", Map.of())));
            } else {
                send(exchange, 200, Map.of("jsonrpc", "2.0", "id", rpc.get("id"),
                        "result", Map.of("content", List.of(Map.of("type", "text",
                                "text", "answer for " + rpc.get("params"))), "isError", false)));
            }
        } else {
            send(exchange, 404, Map.of("error", "not found"));
        }
    }

    private static void send(HttpExchange exchange, int status, Object payload) throws IOException {
        byte[] bytes = payload == null ? new byte[0] : Json.write(payload).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        }
        exchange.close();
    }
}
