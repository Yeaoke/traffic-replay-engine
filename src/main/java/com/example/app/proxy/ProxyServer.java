package com.example.app.proxy;

import com.example.app.config.EngineProperties;
import com.example.app.config.ServerInitializer;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import lombok.extern.log4j.Log4j2;

@Log4j2
public class ProxyServer {
    
    private EngineProperties properties;

    public ProxyServer(EngineProperties properties) {
        this.properties = properties;
    }

    public void run() throws InterruptedException {
        EventLoopGroup connectionGroup = new NioEventLoopGroup();
        EventLoopGroup traffictGroup = new NioEventLoopGroup();

        try {
            ServerBootstrap bootstrap = new ServerBootstrap();

            bootstrap.group(connectionGroup, traffictGroup)
                .channel(NioServerSocketChannel.class)
                .childHandler(new ServerInitializer())
                .option(ChannelOption.SO_BACKLOG, 128)
                .childOption(ChannelOption.SO_KEEPALIVE, true);

            Channel serverChannel = bootstrap
                .bind(properties.host(), properties.port())
                .sync()
                .channel();

            log.info(
                "Прокси слушает хост: {} на порту: {}",
                properties.host(),
                String.valueOf(properties.port())
            );

            serverChannel.closeFuture().sync();
        } finally {
            connectionGroup.shutdownGracefully();
            traffictGroup.shutdownGracefully();
        }
    }
}
