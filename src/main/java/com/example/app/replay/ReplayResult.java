package com.example.app.replay;

import java.time.Duration;
import java.util.UUID;

import com.example.app.dto.output.ProxyResponse;

public record ReplayResult(
    UUID id,
    ProxyResponse originalProxyResponse,
    ProxyResponse replayProxyResponse,
    Duration originalDuration,
    Duration replayDuration,
    String errorMessage
) {}
