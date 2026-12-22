package com.example.app.upstream;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.example.app.config.EngineProperties;
import com.example.app.dto.input.ProxyRequest;
import com.example.app.dto.output.ProxyResponse;
import com.sun.net.httpserver.HttpServer;

import io.netty.handler.codec.http.DefaultHttpHeaders;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.timeout.ReadTimeoutException;
import reactor.core.Exceptions;

class UpstreamClientTest {

    private static final String HOST = "127.0.0.1";
    private static final String PATH = "/messages";
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private HttpServer server;
    private UpstreamClient upstreamClient;
    private CompletableFuture<ProxyRequest> received;

    @BeforeEach
    void setUp() throws IOException {
        received = new CompletableFuture<>();

        server = HttpServer.create(
            new InetSocketAddress(HOST, 0), 0
        );

        int port = server.getAddress().getPort();

        var properties = new EngineProperties(HOST, port);

        upstreamClient = new UpstreamClient(properties);
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private void configureUpstream(int status, String responseBody) {
        server.createContext(PATH, exchange -> {
            try (exchange) {
                String body = new String(
                    exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8
                );

                var headers = new DefaultHttpHeaders();

                exchange.getRequestHeaders().forEach(
                    (name, values) -> headers.set(name, values)
                );

                received.complete(new ProxyRequest(
                    HttpMethod.valueOf(exchange.getRequestMethod()),
                    exchange.getRequestURI().toString(),
                    headers,
                    body
                ));

                if (status == 204) {
                    exchange.sendResponseHeaders(status, -1);
                    return;
                }

                byte[] reply = responseBody.getBytes(
                    StandardCharsets.UTF_8
                );

                exchange.getResponseHeaders().set(
                    "Content-Type",
                    "text/plain; charset=UTF-8"
                );

                exchange.sendResponseHeaders(status, reply.length);
                exchange.getResponseBody().write(reply);
            }
        });

        server.start();
    }

    private ProxyResponse forward(ProxyRequest request) {
        return upstreamClient.forward(request)
                .block(TIMEOUT);
    }

    private void assertRequestEquals(
        ProxyRequest expected,
        ProxyRequest actual
    ) {
        assertEquals(expected.method(), actual.method());
        assertEquals(expected.uri(), actual.uri());
        assertEquals(expected.body(), actual.body());

        assertEquals(
            expected.headers().get(HttpHeaderNames.CONTENT_TYPE),
            actual.headers().get(HttpHeaderNames.CONTENT_TYPE)
        );

        assertEquals(
            expected.headers().get(HttpHeaderNames.ACCEPT),
            actual.headers().get(HttpHeaderNames.ACCEPT)
        );
    }

    private void configureTimeoutUpstream() {
        server.createContext(PATH, exchange -> {
                try (exchange) {
                    Thread.sleep(5000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        );
        server.start();
    }

    @Test
    void checkUpstreamClientWork_OK() throws Exception {
        configureUpstream(201, "OK");

        var request = new ProxyRequest(
            HttpMethod.PUT,
            PATH + "?room=42",
            new DefaultHttpHeaders()
                .set(HttpHeaderNames.ACCEPT, "text/plain")
                .set(HttpHeaderNames.CONTENT_TYPE, "text/plain; charset=UTF-8"),
            "Hello"
        );

        var response = forward(request);
        var actualRequest = received.get(5, TimeUnit.SECONDS);

        assertRequestEquals(request, actualRequest);

        assertNotNull(response);
        assertEquals(201, response.status());
        assertEquals("OK", response.body());
    }

    @Test
    void getRequestWithoutBody_OK() throws Exception {
        configureUpstream(200, "OK");

        var request = new ProxyRequest(
            HttpMethod.GET,
            PATH + "?room=42",
            new DefaultHttpHeaders()
                .set(HttpHeaderNames.ACCEPT, "text/plain"),
            ""
        );

        var response = forward(request);
        var actualRequest = received.get(5, TimeUnit.SECONDS);

        assertRequestEquals(request, actualRequest);

        assertNotNull(response);
        assertEquals(200, response.status());
        assertEquals("OK", response.body());
    }

    @Test
    void getRequest_InternalServerError() {
        configureUpstream(500, "Internal Server Error");

        var request = new ProxyRequest(
            HttpMethod.GET,
            PATH,
            new DefaultHttpHeaders(),
            ""
        );

        var response = forward(request);

        assertNotNull(response);
        assertEquals(500, response.status());
        assertEquals("Internal Server Error", response.body());
    }

    @Test
    void getRequestWithoutBody_NoContent_OK() throws Exception {
        configureUpstream(204, "");

        var request = new ProxyRequest(
            HttpMethod.GET,
            PATH,
            new DefaultHttpHeaders(),
            ""
        );

        var response = forward(request);
        var actualRequest = received.get(5, TimeUnit.SECONDS);

        assertRequestEquals(request, actualRequest);

        assertNotNull(response);
        assertEquals(204, response.status());
        assertEquals("", response.body());
    }

    @Test
    void getRequest_NotFound() {
        configureUpstream(404, "Not Found");

        var request = new ProxyRequest(
            HttpMethod.GET,
            PATH,
            new DefaultHttpHeaders(),
            ""
        );

        var response = forward(request);

        assertNotNull(response);
        assertEquals(404, response.status());
        assertEquals("Not Found", response.body());
    }

    @Test
    void getRequest_ResponseTimeout() throws InterruptedException {
        configureTimeoutUpstream();

        var request = new ProxyRequest(
            HttpMethod.PUT,
            PATH,
            new DefaultHttpHeaders(),
            ""
        );

        var exception = assertThrows(
            RuntimeException.class,
            () -> upstreamClient.forward(request).block(Duration.ofSeconds(10))
        );

        assertInstanceOf(ReadTimeoutException.class, Exceptions.unwrap(exception));
    }
}