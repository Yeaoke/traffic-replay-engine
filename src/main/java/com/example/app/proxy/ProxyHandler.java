package com.example.app.proxy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeoutException;

import com.example.app.dto.input.ProxyRequest;
import com.example.app.dto.output.ProxyResponse;
import com.example.app.recorder.TrafficRecorder;
import com.example.app.upstream.UpstreamClient;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ConnectTimeoutException;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.DefaultHttpHeaders;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpHeaders;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpUtil;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.timeout.ReadTimeoutException;
import io.netty.util.CharsetUtil;
import lombok.extern.log4j.Log4j2;

@Log4j2
public class ProxyHandler extends SimpleChannelInboundHandler<FullHttpRequest> {

    private final UpstreamClient upstreamClient;
    private final TrafficRecorder trafficRecorder;

    public ProxyHandler(
        UpstreamClient upstreamClient,
        TrafficRecorder trafficRecorder
    ) {
        this.upstreamClient = upstreamClient;
        this.trafficRecorder = trafficRecorder;
    }

    @Override
    protected void channelRead0(
        ChannelHandlerContext ctx,
        FullHttpRequest request
    ) {
        Instant timestamp = Instant.now();
        long start = System.nanoTime();

        var version = request.protocolVersion();
        boolean keepAlive = HttpUtil.isKeepAlive(request);

        log.debug(
            "Получен HTTP-запрос: {} {}",
            request.method(),
            request.uri()
        );

        ProxyRequest proxyRequest = new ProxyRequest(
            request.method(),
            request.uri(),
            request.headers().copy(),
            request.content().toString(CharsetUtil.UTF_8)
        );

        upstreamClient.forward(proxyRequest)
            .timeout(Duration.ofSeconds(5))
            .subscribe(
                response -> {
                    Duration duration = Duration.ofNanos(
                        System.nanoTime() - start
                    );

                    saveSafely(
                        proxyRequest,
                        response,
                        timestamp,
                        duration,
                        null
                    );

                    writeResponse(ctx, version, keepAlive, response);
                },
                error -> handleError(
                    ctx,
                    version,
                    keepAlive,
                    proxyRequest,
                    timestamp,
                    start,
                    error
                )
            );
    }

    private void saveSafely(
        ProxyRequest request,
        ProxyResponse response,
        Instant timestamp,
        Duration duration,
        String errorMessage
    ) {
        try {
            trafficRecorder.saveRecord(
                request,
                response,
                timestamp,
                duration,
                errorMessage
            );
        } catch (RuntimeException e) {
            log.error("Ошибка сохранения HTTP-трафика", e);
        }
    }

    private static final List<CharSequence> RESPONSE_HEADERS = List.of(
        HttpHeaderNames.CONTENT_TYPE,
        HttpHeaderNames.CONTENT_LANGUAGE,
        HttpHeaderNames.CACHE_CONTROL,
        HttpHeaderNames.LOCATION
    );

    private void copyResponseHeaders(HttpHeaders source, HttpHeaders target) {
        for (CharSequence name : RESPONSE_HEADERS) {
            if (source.contains(name)) {
                target.set(name, source.getAll(name));
            }
        }
    }

    private void handleError(
        ChannelHandlerContext ctx,
        HttpVersion version,
        boolean keepAlive,
        ProxyRequest request,
        Instant timestamp,
        long start,
        Throwable error
    ) {
        log.warn("Ошибка обращения к upstream", error);

        HttpResponseStatus status = resolveErrorStatus(error);

        Duration duration = Duration.ofNanos(
            System.nanoTime() - start
        );

        ProxyResponse response = new ProxyResponse(
            status.code(),
            new DefaultHttpHeaders().set(
                HttpHeaderNames.CONTENT_TYPE,
                "text/plain; charset=UTF-8"
            ),
            status.reasonPhrase()
        );

        saveSafely(
            request,
            response,
            timestamp,
            duration,
            error.toString()
        );

        writeResponse(ctx, version, keepAlive, response);
    }

    private HttpResponseStatus resolveErrorStatus(Throwable error) {
        if (error instanceof TimeoutException || error instanceof ReadTimeoutException || error instanceof ConnectTimeoutException) {
            return HttpResponseStatus.GATEWAY_TIMEOUT;
        }

        return HttpResponseStatus.BAD_GATEWAY;
    }
    
    private void writeResponse(
        ChannelHandlerContext ctx,
        HttpVersion version,
        boolean keepAlive,
        ProxyResponse proxyResponse
    ) {
        ByteBuf body = Unpooled.copiedBuffer(proxyResponse.body(), CharsetUtil.UTF_8);
        
        FullHttpResponse response = new DefaultFullHttpResponse(
            version,
            HttpResponseStatus.valueOf(proxyResponse.status()),
            body
        );

        copyResponseHeaders(proxyResponse.headers(), response.headers());

        HttpUtil.setContentLength(response, body.readableBytes());
        HttpUtil.setKeepAlive(response, keepAlive);

        var write = ctx.writeAndFlush(response);
        
        if (!keepAlive) {
            write.addListener(ChannelFutureListener.CLOSE);
        }
    }
}
