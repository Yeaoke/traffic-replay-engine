package com.example.app.proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.example.app.upstream.UpstreamClient;
import com.example.app.upstream.UpstreamClient.UpstreamResponse;

import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.DefaultFullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.util.CharsetUtil;
import reactor.core.publisher.Mono;

@ExtendWith(MockitoExtension.class)
class ProxyHandlerTest {
    
    @InjectMocks 
    private ProxyHandler proxyHandler;

    @Mock
    private UpstreamClient upstreamClient;

    @Test
    void checkProxyHandlerWork_StatusCreated() {
        String message = "Hello";
        String bodyResponse = "OK";
        UpstreamResponse upstreamResponse = new UpstreamResponse(201, bodyResponse);
        
        when(upstreamClient.postMessage("/messages", message))
            .thenReturn(Mono.just(upstreamResponse));

        EmbeddedChannel channel = new EmbeddedChannel(new ProxyHandler(upstreamClient));        

        try {
            var req = new DefaultFullHttpRequest(
                HttpVersion.HTTP_1_1,
                HttpMethod.POST,
                "/messages",
                Unpooled.copiedBuffer(message, CharsetUtil.UTF_8)
            );
            channel.writeInbound(req);

            verify(upstreamClient).postMessage("/messages", message);

            FullHttpResponse res = channel.readOutbound();
            assertNotNull(res);
            try {
                assertEquals(HttpResponseStatus.CREATED, res.status());
                assertEquals(bodyResponse, res.content().toString(CharsetUtil.UTF_8));
            } finally {
                res.release();
            }


        } finally {
            channel.finishAndReleaseAll();
        }
    }
    
}
