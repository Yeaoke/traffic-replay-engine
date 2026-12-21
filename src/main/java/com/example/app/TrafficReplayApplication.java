package com.example.app;

import com.example.app.config.EngineProperties;
import com.example.app.proxy.ProxyServer;
import com.example.app.recorder.TrafficRecorder;
import com.example.app.storage.InMemoryTrafficStorage;
import com.example.app.storage.TrafficStorage;
import com.example.app.upstream.UpstreamClient;

public final class TrafficReplayApplication {

    private TrafficReplayApplication() {}

    public static void main(String[] args) {
        TrafficStorage storage = new InMemoryTrafficStorage(10);
        
        var engineProperties = new EngineProperties("127.0.0.1", 8080);
        var upstreamProperties = new EngineProperties("127.0.0.1", 8081);
        var trafficRecorder = new TrafficRecorder(storage);

        var upstreamClient = new UpstreamClient(upstreamProperties);
        var proxyServer = new ProxyServer(engineProperties, upstreamClient, trafficRecorder);

        try {
            var serverChannel = proxyServer.start();
            try {
                serverChannel.closeFuture().sync();
            } finally {
                serverChannel.close();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}