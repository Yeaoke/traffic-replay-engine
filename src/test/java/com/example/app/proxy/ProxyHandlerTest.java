package com.example.app.proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.example.app.dto.input.ProxyRequest;
import com.example.app.dto.output.ProxyResponse;
import com.example.app.upstream.UpstreamClient;

import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.DefaultFullHttpRequest;
import io.netty.handler.codec.http.DefaultHttpHeaders;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.timeout.ReadTimeoutException;
import io.netty.util.CharsetUtil;
import reactor.core.publisher.Mono;
import java.net.ConnectException;

@ExtendWith(MockitoExtension.class)
class ProxyHandlerTest {
    
    private final static String message = "OK";
    private final static String bodyResponse = "";

    private EmbeddedChannel channel;

    @BeforeEach
    void setUp () {
        channel = new EmbeddedChannel(new ProxyHandler(upstreamClient));
    }

    @InjectMocks
    private ProxyHandler proxyHandler;

    @Mock
    private UpstreamClient upstreamClient;

    @Test
    void checkProxyHandlerWork_StatusCreated() {
        ProxyResponse proxyResponse = new ProxyResponse(
            201,
            new DefaultHttpHeaders(),
            bodyResponse
        );
        
        ArgumentCaptor<ProxyRequest> captor = ArgumentCaptor.forClass(ProxyRequest.class);

        when(upstreamClient.forward(any(ProxyRequest.class)))
            .thenReturn(Mono.just(proxyResponse));

        try {
            var req = new DefaultFullHttpRequest(
                HttpVersion.HTTP_1_1,
                HttpMethod.POST,
                "/messages",
                Unpooled.copiedBuffer(message, CharsetUtil.UTF_8)
            );
            channel.writeInbound(req);

            verify(upstreamClient).forward(captor.capture());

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

    @Test
    void shouldReturnBadGatewayWhenUpstreamUnavailable() {
        when(upstreamClient.forward(any(ProxyRequest.class)))
                    .thenReturn(Mono.error(new ConnectException("Connection refused")));
    
        try {
            var request = new DefaultFullHttpRequest(
                HttpVersion.HTTP_1_1,
                HttpMethod.GET,
                "/messages"
            );

            channel.writeInbound(request);
            
            FullHttpResponse response = channel.readOutbound();

            assertNotNull(response);

            try {
                assertEquals(HttpResponseStatus.BAD_GATEWAY, response.status());
            } finally {
                response.release();
            }

        } finally {
            channel.finishAndReleaseAll();
        }
    }

    @Test
    void shouldReturnBadGatewayTimeout() {
        when(upstreamClient.forward(any(ProxyRequest.class)))
                    .thenReturn(Mono.error(ReadTimeoutException.INSTANCE));
    
        try {
            var request = new DefaultFullHttpRequest(
                HttpVersion.HTTP_1_1,
                HttpMethod.GET,
                "/messages"
            );

            channel.writeInbound(request);
            
            FullHttpResponse response = channel.readOutbound();

            assertNotNull(response);

            
            try {
                assertEquals(HttpResponseStatus.GATEWAY_TIMEOUT, response.status());
            } finally {
                response.release();
            }

        } finally {
            channel.finishAndReleaseAll();
        }
    }
}
