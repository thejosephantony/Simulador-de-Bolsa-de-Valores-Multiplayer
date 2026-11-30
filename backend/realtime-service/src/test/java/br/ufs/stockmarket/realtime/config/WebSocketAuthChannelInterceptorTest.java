package br.ufs.stockmarket.realtime.config;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WebSocketAuthChannelInterceptorTest {
    private final JwtDecoder decoder = mock(JwtDecoder.class);
    private final MessageChannel channel = mock(MessageChannel.class);
    private final WebSocketAuthChannelInterceptor interceptor = new WebSocketAuthChannelInterceptor(decoder);

    private Message<byte[]> frame(StompHeaderAccessor accessor) {
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    @Test
    void rejectsConnectWithoutToken() {
        var headers = StompHeaderAccessor.create(StompCommand.CONNECT);
        headers.setSessionId("session");
        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(frame(headers), channel));
    }

    @Test
    void bindsUuidAndDeniesOtherDestinationsAndSend() {
        String userId = UUID.randomUUID().toString();
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "HS256").subject(userId)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        when(decoder.decode("token")).thenReturn(jwt);
        var connect = StompHeaderAccessor.create(StompCommand.CONNECT);
        connect.setSessionId("session");
        connect.setNativeHeader("Authorization", "Bearer token");
        interceptor.preSend(frame(connect), channel);
        assertEquals(userId, connect.getUser().getName());

        var subscribe = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        subscribe.setUser(connect.getUser());
        subscribe.setDestination("/user/queue/orders");
        assertNotNull(interceptor.preSend(frame(subscribe), channel));
        subscribe.setDestination("/queue/orders-user-other");
        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(frame(subscribe), channel));

        var send = StompHeaderAccessor.create(StompCommand.SEND);
        send.setUser(connect.getUser());
        send.setDestination("/topic/market");
        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(frame(send), channel));
    }

    @Test
    void rejectsExpiredTokenEvenIfDecoderReturnsIt() {
        Jwt jwt = Jwt.withTokenValue("expired").header("alg", "HS256").subject(UUID.randomUUID().toString())
                .issuedAt(Instant.now().minusSeconds(120)).expiresAt(Instant.now().minusSeconds(60)).build();
        when(decoder.decode("expired")).thenReturn(jwt);
        var headers = StompHeaderAccessor.create(StompCommand.CONNECT);
        headers.setSessionId("session");
        headers.setNativeHeader("Authorization", "Bearer expired");
        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(frame(headers), channel));
    }
}
