package com.example.app.config;

import com.example.app.proxy.ProxyHandler;
import com.example.app.recorder.TrafficRecorder;
import com.example.app.upstream.UpstreamClient;

import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelPipeline;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class ServerInitializer extends ChannelInitializer<Channel> {

    private final UpstreamClient upstreamClient;
    private final TrafficRecorder trafficRecorder;

    @Override
    protected void initChannel(Channel ch) throws Exception {
        ChannelPipeline pipeline = ch.pipeline();

        pipeline.addLast(new HttpServerCodec());
        pipeline.addLast(new HttpObjectAggregator(65536));
        pipeline.addLast(new ProxyHandler(upstreamClient, trafficRecorder));
    }
}
