package com.example.app.recorder;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import com.example.app.dto.input.ProxyRequest;
import com.example.app.dto.output.ProxyResponse;

public record TrafficRecord(
    UUID id,
    Instant timestamp,
    ProxyRequest proxyRequest,
    ProxyResponse proxyResponse,
    Duration duration,
    String errorMessage
) {}