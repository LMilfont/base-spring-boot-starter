package com.example.evm.core;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

/**
 * Minimal HTTP server used by tests to exercise real JSON-RPC traffic.
 */
final class RpcTestServer implements AutoCloseable {

    private final HttpServer server;

    private final AtomicInteger requests = new AtomicInteger();

    private RpcTestServer(HttpHandler handler) throws IOException {
        this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        this.server.createContext("/", exchange -> {
            this.requests.incrementAndGet();
            handler.handle(exchange);
        });
        this.server.start();
    }

    static RpcTestServer start(HttpHandler handler) throws IOException {
        return new RpcTestServer(handler);
    }

    static RpcTestServer status(int status, String body) throws IOException {
        return start(exchange -> respond(exchange, status, body));
    }

    static RpcTestServer json(String result) throws IOException {
        return status(200, "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":" + result + "}");
    }

    static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    String url() {
        return "http://127.0.0.1:" + this.server.getAddress().getPort();
    }

    int requests() {
        return this.requests.get();
    }

    @Override
    public void close() {
        this.server.stop(0);
    }
}
