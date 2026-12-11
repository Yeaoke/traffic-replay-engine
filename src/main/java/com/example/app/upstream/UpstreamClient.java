package com.example.app.upstream;

import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

import java.nio.charset.StandardCharsets;

import com.example.app.config.EngineProperties;

import io.netty.handler.codec.http.HttpHeaderNames;

public class UpstreamClient {

    private HttpClient httpClient;

    public UpstreamClient(EngineProperties properties) {
        this.httpClient = HttpClient.create()
            .host(properties.host())
            .port(properties.port())
            .headers(headers -> headers.set(
                HttpHeaderNames.CONTENT_TYPE, "text/plain; charset=UTF-8"        
            )
        );
    }

    /* path - для примера /message или /data, message - json */
    public Mono<UpstreamResponse> postMessage(String path, String message) {
        return httpClient.post()
                .uri(path)
                .send(
                    (req, outbound) -> outbound.sendString(Mono.just(message), StandardCharsets.UTF_8))
                .responseSingle(
                    (res, body) -> body.asString(StandardCharsets.UTF_8)
                                    .defaultIfEmpty("")
                                    .map(text -> new UpstreamResponse(res.status().code(), text)));
    } 

    public record UpstreamResponse(int status, String body) {}
}
