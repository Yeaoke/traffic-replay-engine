package com.example.app.proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;

import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.DefaultFullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.util.CharsetUtil;

@ExtendWith(MockitoExtension.class)
class ProxyHandlerTest {
    
    @InjectMocks 
    private ProxyHandler proxyHandler;

    @Test
    void checkProxyHandlerWork_OK() {
        EmbeddedChannel channel = new EmbeddedChannel(proxyHandler);

        try {
            String message = "Привет";

            var request = new DefaultFullHttpRequest(
                HttpVersion.HTTP_1_1,
                HttpMethod.POST,
                "/sample",
                Unpooled.copiedBuffer(message, CharsetUtil.UTF_8)
            );
            channel.writeInbound(request);

            FullHttpResponse response = channel.readOutbound();
            assertNotNull(response);

            try {
                assertEquals(HttpResponseStatus.OK, response.status());
                assertEquals("Привет", response.content().toString(StandardCharsets.UTF_8));
            } finally {
                response.release();
            }
        } finally {
            channel.finishAndReleaseAll();
        }
    }
    
}
