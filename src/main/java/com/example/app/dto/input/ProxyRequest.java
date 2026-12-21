package com.example.app.dto.input;

import io.netty.handler.codec.http.HttpHeaders;
import io.netty.handler.codec.http.HttpMethod;

public record ProxyRequest(
    HttpMethod method,
    String uri,
    HttpHeaders headers,
    String body 
) {}
