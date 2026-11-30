package br.ufs.stockmarket.realtime.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WebSocketOutboundSecurityTest {

    private final Instant now =
            Instant.parse("2026-11-30T12:00:00Z");

    private Clock clock;
    private JwtDecoder decoder;
    private MessageChannel channel;
    private WebSocketAuthChannelInterceptor interceptor;

    @BeforeEach
    void setUp() {

        clock = mock(Clock.class);
        decoder = mock(JwtDecoder.class);
        channel = mock(MessageChannel.class);

        when(clock.instant()).thenReturn(now);

        interceptor =
                new WebSocketAuthChannelInterceptor(decoder, clock);
    }

    private void authenticate(String sessionId) {

        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .subject(UUID.randomUUID().toString())
                .issuedAt(now.minusSeconds(60))
                .expiresAt(now.plusSeconds(300))
                .build();

        when(decoder.decode("test-token")).thenReturn(jwt);

        StompHeaderAccessor accessor =
                StompHeaderAccessor.create(StompCommand.CONNECT);

        accessor.setSessionId(sessionId);

        accessor.setNativeHeader(
                "Authorization", "Bearer test-token"
        );

        accessor.setLeaveMutable(true);

        interceptor.preSend(
                MessageBuilder.createMessage(
                        new byte[0],
                        accessor.getMessageHeaders()
                ),
                channel
        );
    }

    private Message<byte[]> notification(String sessionId) {

        SimpMessageHeaderAccessor accessor =
                SimpMessageHeaderAccessor.create(
                        SimpMessageType.MESSAGE
                );

        accessor.setSessionId(sessionId);

        return MessageBuilder.createMessage(
                new byte[0],
                accessor.getMessageHeaders()
        );
    }

    @Test
    void devePermitirNotificacaoParaSessaoValida() {

        authenticate("session-1");

        assertNotNull(
                interceptor.outboundInterceptor().preSend(
                        notification("session-1"), channel
                )
        );
    }

    @Test
    void deveBloquearSessaoDesconhecida() {

        assertNull(
                interceptor.outboundInterceptor().preSend(
                        notification("unknown"), channel
                )
        );
    }

    @Test
    void deveBloquearNotificacaoAposExpiracao() {

        authenticate("session-1");

        when(clock.instant())
                .thenReturn(now.plusSeconds(301));

        assertNull(
                interceptor.outboundInterceptor().preSend(
                        notification("session-1"), channel
                )
        );
    }

    @Test
    void deveRemoverSessaoAposDesconexao() {

        authenticate("session-1");

        StompHeaderAccessor accessor =
                StompHeaderAccessor.create(
                        StompCommand.DISCONNECT
                );

        accessor.setSessionId("session-1");
        accessor.setLeaveMutable(true);

        interceptor.preSend(
                MessageBuilder.createMessage(
                        new byte[0],
                        accessor.getMessageHeaders()
                ),
                channel
        );

        assertNull(
                interceptor.outboundInterceptor().preSend(
                        notification("session-1"), channel
                )
        );
    }

    @Test
    void devePreservarMensagensDeControle() {

        SimpMessageHeaderAccessor accessor =
                SimpMessageHeaderAccessor.create(
                        SimpMessageType.CONNECT_ACK
                );

        Message<byte[]> message =
                MessageBuilder.createMessage(
                        new byte[0],
                        accessor.getMessageHeaders()
                );

        assertSame(
                message,
                interceptor.outboundInterceptor()
                        .preSend(message, channel)
        );
    }
}