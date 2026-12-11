package com.example.app.proxy;

import com.example.app.upstream.UpstreamClient;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpUtil;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.util.CharsetUtil;
import lombok.extern.log4j.Log4j2;

@Log4j2
public class ProxyHandler extends SimpleChannelInboundHandler<FullHttpRequest> {

    private final UpstreamClient upstreamClient;

    public ProxyHandler(UpstreamClient upstreamClient) {
        this.upstreamClient = upstreamClient;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, FullHttpRequest request) throws Exception {        
        String uri = request.uri();
        var version = request.protocolVersion();
        String message = request.content().toString(CharsetUtil.UTF_8);
        boolean keepAlive = HttpUtil.isKeepAlive(request);

        log.debug(
            "Получен HTTP-запрос: {} {}",
            request.uri(),
            request.method()
        );

        upstreamClient.postMessage(uri, message).subscribe(
            upstream -> writeResponse(
                        ctx,
                        version,
                        keepAlive,
                        HttpResponseStatus.valueOf(upstream.status()),
                        upstream.body()
                ),
            error -> { 
                    log.warn("Ошибка запроса к upstream: {}", uri, error);
                    writeResponse(
                        ctx,
                        version,
                        keepAlive,
                        HttpResponseStatus.BAD_GATEWAY,
                        "Bad Gateway"
                    );
                }
        );

    }
 
    
    private void writeResponse(
        ChannelHandlerContext ctx,
        HttpVersion version,
        boolean keepAlive,
        HttpResponseStatus status,
        String text
    ) {
        ByteBuf body = Unpooled.copiedBuffer(text, CharsetUtil.UTF_8);
        FullHttpResponse response = new DefaultFullHttpResponse(version, status, body);

        response.headers().set(HttpHeaderNames.CONTENT_TYPE, "text/plain; charset=UTF-8");
        HttpUtil.setContentLength(response, body.readableBytes());
        HttpUtil.setKeepAlive(response, keepAlive);

        var write = ctx.writeAndFlush(response);
        if (!keepAlive) {
            write.addListener(ChannelFutureListener.CLOSE);
        }
    }
}
