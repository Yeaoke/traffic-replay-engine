package com.example.app.upstream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;

import com.example.app.config.EngineProperties;
import com.example.app.proxy.ProxyHandler;

import com.sun.net.httpserver.*;

import io.netty.util.CharsetUtil;

class UpstreamClientTest {
    
    @InjectMocks
    private ProxyHandler proxyHandler;

    record ReceivedRequest(String method, String path, String body) {};

    @Test
    void checkUpstreamClientWork_OK() throws IOException, InterruptedException, ExecutionException, TimeoutException {
        var received = new CompletableFuture<ReceivedRequest>();        
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    
        server.createContext("/messages",
            exchange -> {
                try (exchange) {
                    String body = new String(exchange.getRequestBody().readAllBytes(), CharsetUtil.UTF_8);
                    received.complete(new ReceivedRequest(
                            exchange.getRequestMethod(),
                            exchange.getRequestURI().toString(),
                            body
                        )
                    );

                    byte[] reply = "OK".getBytes(StandardCharsets.UTF_8);

                    exchange.getResponseHeaders().set("Content-Type","text/plain; charset=UTF-8");
                    exchange.sendResponseHeaders(201, reply.length);
                    exchange.getResponseBody().write(reply);
                }
            }
        );

        server.start();
        try {
            int port = server.getAddress().getPort();
            var properties = new EngineProperties("127.0.0.1", port);
            var upstreamClient = new UpstreamClient(properties);

            var response = upstreamClient.postMessage("/messages", "Hello")
                    .block(Duration.ofSeconds(5));

            assertNotNull(response);
            assertEquals(201, response.status());
            assertEquals("OK", response.body());
        } finally {
            server.stop(0);
        }
    }

}
