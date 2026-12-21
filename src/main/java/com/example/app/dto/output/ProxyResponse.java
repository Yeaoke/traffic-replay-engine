package com.example.app.dto.output;

import io.netty.handler.codec.http.HttpHeaders;

public record ProxyResponse(
    int status,
    HttpHeaders headers,
    String body
) {}
