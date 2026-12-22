package com.example.app;

import com.example.app.comparison.ResponseComparator;
import com.example.app.config.EngineProperties;
import com.example.app.console.ConsoleHandler;
import com.example.app.proxy.ProxyServer;
import com.example.app.recorder.TrafficRecorder;
import com.example.app.replay.ReplayEngine;
import com.example.app.storage.InMemoryTrafficStorage;
import com.example.app.storage.TrafficStorage;
import com.example.app.upstream.UpstreamClient;

import lombok.extern.log4j.Log4j2;

@Log4j2
public final class TrafficReplayApplication {

    private TrafficReplayApplication() {}

    public static void main(String[] args) {
        TrafficStorage storage = new InMemoryTrafficStorage(100);

        var engineProperties = new EngineProperties("127.0.0.1", 8080);
        var upstreamProperties = new EngineProperties("127.0.0.1", 8081);
        var replayProperties = new EngineProperties("127.0.0.1", 8082);

        var trafficRecorder = new TrafficRecorder(storage);

        var upstreamClient = new UpstreamClient(upstreamProperties);
        var replayClient = new UpstreamClient(replayProperties);

        var proxyServer = new ProxyServer(
            engineProperties,
            upstreamClient,
            trafficRecorder
        );

        var replayEngine = new ReplayEngine(storage, replayClient);
        var comparator = new ResponseComparator();

        var console = new ConsoleHandler(
            storage,
            replayEngine,
            comparator
        );

        try {
            var serverChannel = proxyServer.start();

            try {
                console.run();
            } finally {
                serverChannel.close().sync();
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Работа приложения прервана", e);
        }
    }
}