package com.example.app.replay;

import java.time.Duration;
import java.util.UUID;

import com.example.app.recorder.TrafficRecord;
import com.example.app.storage.TrafficStorage;
import com.example.app.upstream.UpstreamClient;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public class ReplayEngine {
    
    private static final Duration REPLAY_TIMEOUT = Duration.ofSeconds(5);

    private final TrafficStorage trafficStorage;
    private final UpstreamClient upstreamClient;

    public ReplayEngine(
        TrafficStorage trafficStorage,
        UpstreamClient upstreamClient
    ) {
        this.trafficStorage = trafficStorage;
        this.upstreamClient = upstreamClient;
    }

    private Mono<ReplayResult> replayRecord(TrafficRecord record) {
        return Mono.defer(() -> {
            long start = System.nanoTime();

            return upstreamClient.forward(record.proxyRequest())
                .timeout(REPLAY_TIMEOUT)
                .map(response -> new ReplayResult(
                    record.id(),
                    record.proxyResponse(),
                    response,
                    record.duration(),
                    Duration.ofNanos(System.nanoTime() - start),
                    null
                ))
                .onErrorResume(error -> Mono.just(
                    new ReplayResult(
                        record.id(),
                        record.proxyResponse(),
                        null,
                        record.duration(),
                        Duration.ofNanos(System.nanoTime() - start),
                        error.toString()
                    )
                ));
        });
    }

    public Mono<ReplayResult> replay(UUID id) {
        return Mono.defer(() -> {
            TrafficRecord record = trafficStorage.findById(id)
                .orElseThrow(() ->
                    new IllegalArgumentException("Record not found: " + id)
                );

            return replayRecord(record);
        });
    }

    public Flux<ReplayResult> replayAll() {
        return Flux.defer(() ->
            Flux.fromIterable(trafficStorage.findAll()).concatMap(this::replayRecord)
        );
    }
}
