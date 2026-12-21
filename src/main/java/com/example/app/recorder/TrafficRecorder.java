package com.example.app.recorder;

import java.time.Duration;
import java.time.Instant;

import com.example.app.dto.input.ProxyRequest;
import com.example.app.dto.output.ProxyResponse;
import com.example.app.storage.TrafficStorage;
import com.github.f4b6a3.uuid.UuidCreator;

public class TrafficRecorder {
    
    private final TrafficStorage storage;

    public TrafficRecorder(TrafficStorage storage) {
        this.storage = storage;
    }

    public void saveRecord(
        ProxyRequest proxyRequest,
        ProxyResponse proxyResponse,
        Instant timestamp,
        Duration duration,
        String errorMessage
    ) {
        TrafficRecord record = new TrafficRecord(
            UuidCreator.getTimeOrderedEpoch(),
            timestamp,
            proxyRequest,
            proxyResponse,
            duration,
            errorMessage  
        );

        storage.save(record);
    }
}
