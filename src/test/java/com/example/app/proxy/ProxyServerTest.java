package com.example.app.proxy;

import static org.junit.Assert.*;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.example.app.config.EngineProperties;
import com.example.app.recorder.TrafficRecorder;
import com.example.app.storage.TrafficStorage;
import com.example.app.upstream.UpstreamClient;
import com.sun.net.httpserver.*;

@ExtendWith(MockitoExtension.class)
class ProxyServerTest {

    @Mock
    private ProxyHandler proxyHandler;

    @Mock
    private TrafficStorage trafficStorage;

    record ReceivedRequest(String method, String path, String body) {}

    @Test
    void checkProxyServerWork_POST_OK() throws InterruptedException, IOException, ExecutionException, TimeoutException {
        var upstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var received = new CompletableFuture<ReceivedRequest>();

        upstream.createContext("/messages", exchange -> {
            try (exchange) {
                var body = new String(
                    exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8
                );

                received.complete(new ReceivedRequest(
                    exchange.getRequestMethod(),
                    exchange.getRequestURI().toString(),
                    body
                ));

                byte[] reply = "OK".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(201, reply.length);
                exchange.getResponseBody().write(reply);
            }
        });
        
        upstream.start();

        try {
            var upstreamProperties = new EngineProperties("127.0.0.1", upstream.getAddress().getPort());
            var proxyProperties = new EngineProperties("127.0.0.1", 0);
            var trafficRecorder = new TrafficRecorder(trafficStorage);

            UpstreamClient upstreamClient = new UpstreamClient(upstreamProperties);
            ProxyServer proxyServer = new ProxyServer(proxyProperties, upstreamClient, trafficRecorder);

            var channel = proxyServer.start();

            try (var client = HttpClient.newHttpClient()) {
                int proxyPort = ((InetSocketAddress) channel.localAddress()).getPort();

                var request = HttpRequest.newBuilder(
                    URI.create("http://127.0.0.1:" + proxyPort + "/messages")
                )
                .timeout(Duration.ofSeconds(5))
                .POST(HttpRequest.BodyPublishers.ofString("Hello"))
                .build();
                
                var response = client.send(request, HttpResponse.BodyHandlers.ofString());

                assertEquals(201, response.statusCode());
                assertEquals("OK", response.body());
                assertEquals(new ReceivedRequest("POST", "/messages", "Hello"), received.get(5, TimeUnit.SECONDS));
            } finally {
                channel.close().sync();
            }
        } finally {
            upstream.stop(0);
        }
    }
}
