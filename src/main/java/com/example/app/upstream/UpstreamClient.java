package com.example.app.upstream;

import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import com.example.app.config.EngineProperties;
import com.example.app.dto.input.ProxyRequest;
import com.example.app.dto.output.ProxyResponse;

import io.netty.channel.ChannelOption;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpHeaders;

public class UpstreamClient {

    private HttpClient httpClient;

    public UpstreamClient(EngineProperties properties) {
        this.httpClient = HttpClient.create()
            .host(properties.host())
            .port(properties.port())
            .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 3000)
            .responseTimeout(Duration.ofSeconds(5));
    }

    public Mono<ProxyResponse> forward(ProxyRequest request) {
        return httpClient
                .headers(headers -> copyHeaders(request.headers(), headers))
                .request(request.method())
                .uri(request.uri())
                .send(
                    (req, outbound) -> outbound.sendString(Mono.just(request.body()), StandardCharsets.UTF_8))
                .responseSingle(
                    (res, body) -> body.asString(StandardCharsets.UTF_8)
                                    .defaultIfEmpty("")
                                    .map(text -> new ProxyResponse(
                                        res.status().code(),
                                        res.responseHeaders().copy(),
                                        text
                                        )
                                    )
                                );
    }

    private void copyHeaders(HttpHeaders source, HttpHeaders target) {
        List<CharSequence> allowedType = List.of(
            HttpHeaderNames.CONTENT_TYPE,
            HttpHeaderNames.ACCEPT,
            HttpHeaderNames.ACCEPT_LANGUAGE,
            HttpHeaderNames.USER_AGENT
        );

        for (CharSequence name : allowedType) {
            if (source.contains(name)) {
                target.set(name, source.getAll(name));
            }
        }
    }
}
