package com.example.app.proxy;

import com.example.app.config.EngineProperties;
import com.example.app.config.ServerInitializer;
import com.example.app.recorder.TrafficRecorder;
import com.example.app.upstream.UpstreamClient;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;

@Log4j2
@RequiredArgsConstructor
public class ProxyServer {
    
    private final EngineProperties properties;
    private final UpstreamClient upstreamClient;
    private final TrafficRecorder trafficRecorder;

    public Channel start() throws InterruptedException {
        EventLoopGroup connectionGroup = new NioEventLoopGroup();
        EventLoopGroup traffictGroup = new NioEventLoopGroup();

        boolean started = false;
        try {
            ServerBootstrap bootstrap = new ServerBootstrap();

            bootstrap.group(connectionGroup, traffictGroup)
                .channel(NioServerSocketChannel.class)
                .childHandler(new ServerInitializer(upstreamClient, trafficRecorder))
                .option(ChannelOption.SO_BACKLOG, 128)
                .childOption(ChannelOption.SO_KEEPALIVE, true);

            log.info(
                "Прокси слушает хост: {} на порту: {}",
                properties.host(),
                String.valueOf(properties.port())
            );

            Channel serverChannel = bootstrap
                    .bind(properties.host(), properties.port())
                    .sync()
                    .channel();

            serverChannel.closeFuture().addListener(
                future -> {
                    connectionGroup.shutdownGracefully();
                    traffictGroup.shutdownGracefully();
                }
            );
            
            started = true;
            
            return serverChannel;
        } finally {
            if (!started) {
                connectionGroup.shutdownGracefully();
                traffictGroup.shutdownGracefully();
            }
        }
    }
}
