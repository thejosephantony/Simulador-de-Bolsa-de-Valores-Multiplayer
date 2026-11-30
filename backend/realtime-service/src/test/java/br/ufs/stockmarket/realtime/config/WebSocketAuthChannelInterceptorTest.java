
package br.ufs.stockmarket.realtime.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WebSocketAuthChannelInterceptorTest {

    private JwtDecoder jwtDecoder;
    private MessageChannel channel;
    private WebSocketAuthChannelInterceptor interceptor;

    private final String userId = UUID.randomUUID().toString();

    @BeforeEach
    void setUp() {
        jwtDecoder = mock(JwtDecoder.class);
        channel = mock(MessageChannel.class);

        interceptor =
                new WebSocketAuthChannelInterceptor(jwtDecoder);
    }

    private Jwt createToken(Instant expiration) {
        return Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .subject(userId)
                .issuedAt(Instant.now().minusSeconds(3600))
                .expiresAt(expiration)
                .build();
    }

    private Message<byte[]> createMessage(
            StompHeaderAccessor accessor
    ) {
        accessor.setLeaveMutable(true);

        return MessageBuilder.createMessage(
                new byte[0],
                accessor.getMessageHeaders()
        );
    }

    private StompHeaderAccessor authenticatedAccessor(
            StompCommand command,
            String destination
    ) {
        Jwt jwt = createToken(
                Instant.now().plusSeconds(3600)
        );

        StompHeaderAccessor accessor =
                StompHeaderAccessor.create(command);

        accessor.setSessionId("session-test");

        accessor.setUser(
                new JwtAuthenticationToken(
                        jwt,
                        List.of(),
                        userId
                )
        );

        if (destination != null) {
            accessor.setDestination(destination);
        }

        return accessor;
    }

    @Test
    void devePermitirConexaoComTokenValido() {

        Jwt jwt = createToken(
                Instant.now().plusSeconds(3600)
        );

        when(jwtDecoder.decode("test-token"))
                .thenReturn(jwt);

        StompHeaderAccessor accessor =
                StompHeaderAccessor.create(
                        StompCommand.CONNECT
                );

        accessor.setSessionId("session-test");

        accessor.setNativeHeader(
                "Authorization",
                "Bearer test-token"
        );

        Message<byte[]> message = createMessage(accessor);

        assertNotNull(
                interceptor.preSend(message, channel)
        );

        assertNotNull(accessor.getUser());

        assertEquals(
                userId,
                accessor.getUser().getName()
        );

        assertNull(
                accessor.getNativeHeader("Authorization")
        );
    }

    @Test
    void deveBloquearConexaoSemToken() {

        StompHeaderAccessor accessor =
                StompHeaderAccessor.create(
                        StompCommand.CONNECT
                );

        assertThrows(
                AccessDeniedException.class,
                () -> interceptor.preSend(
                        createMessage(accessor),
                        channel
                )
        );
    }

    @Test
    void deveBloquearTokenInvalido() {

        when(jwtDecoder.decode("invalid-token"))
                .thenThrow(
                        new JwtException("Token invalido")
                );

        StompHeaderAccessor accessor =
                StompHeaderAccessor.create(
                        StompCommand.CONNECT
                );

        accessor.setNativeHeader(
                "Authorization",
                "Bearer invalid-token"
        );

        assertThrows(
                AccessDeniedException.class,
                () -> interceptor.preSend(
                        createMessage(accessor),
                        channel
                )
        );
    }

    @Test
    void deveBloquearTokenExpirado() {

        Jwt jwt = createToken(
                Instant.now().minusSeconds(60)
        );

        when(jwtDecoder.decode("test-token"))
                .thenReturn(jwt);

        StompHeaderAccessor accessor =
                StompHeaderAccessor.create(
                        StompCommand.CONNECT
                );

        accessor.setNativeHeader(
                "Authorization",
                "Bearer test-token"
        );

        assertThrows(
                AccessDeniedException.class,
                () -> interceptor.preSend(
                        createMessage(accessor),
                        channel
                )
        );
    }

    @Test
    void devePermitirInscricaoEmTopicoPublico() {

        StompHeaderAccessor accessor =
                authenticatedAccessor(
                        StompCommand.SUBSCRIBE,
                        "/topic/market"
                );

        assertNotNull(
                interceptor.preSend(
                        createMessage(accessor),
                        channel
                )
        );
    }

    @Test
    void devePermitirInscricaoEmFilaPrivada() {

        StompHeaderAccessor accessor =
                authenticatedAccessor(
                        StompCommand.SUBSCRIBE,
                        "/user/queue/orders"
                );

        assertNotNull(
                interceptor.preSend(
                        createMessage(accessor),
                        channel
                )
        );
    }

    @Test
    void deveBloquearInscricaoEmFilaDeOutroUsuario() {

        StompHeaderAccessor accessor =
                authenticatedAccessor(
                        StompCommand.SUBSCRIBE,
                        "/user/outro-usuario/queue/orders"
                );

        assertThrows(
                AccessDeniedException.class,
                () -> interceptor.preSend(
                        createMessage(accessor),
                        channel
                )
        );
    }

    @Test
    void deveBloquearPublicacaoDiretaNoBroker() {

        StompHeaderAccessor accessor =
                authenticatedAccessor(
                        StompCommand.SEND,
                        "/topic/market"
                );

        assertThrows(
                AccessDeniedException.class,
                () -> interceptor.preSend(
                        createMessage(accessor),
                        channel
                )
        );
    }

    @Test
    void devePermitirDesconexao() {

        StompHeaderAccessor accessor =
                StompHeaderAccessor.create(
                        StompCommand.DISCONNECT
                );

        assertNotNull(
                interceptor.preSend(
                        createMessage(accessor),
                        channel
                )
        );
    }

    @Test
    void deveBloquearInscricaoSemAutenticacao() {

        StompHeaderAccessor accessor =
                StompHeaderAccessor.create(
                        StompCommand.SUBSCRIBE
                );

        accessor.setDestination("/topic/market");

        assertThrows(
                AccessDeniedException.class,
                () -> interceptor.preSend(
                        createMessage(accessor),
                        channel
                )
        );
    }

    @Test
    void deveBloquearInscricaoComSessaoExpirada() {

        Jwt jwt = createToken(
                Instant.now().minusSeconds(60)
        );

        StompHeaderAccessor accessor =
                StompHeaderAccessor.create(
                        StompCommand.SUBSCRIBE
                );

        accessor.setDestination("/user/queue/portfolio");

        accessor.setUser(
                new JwtAuthenticationToken(
                        jwt,
                        List.of(),
                        userId
                )
        );

        assertThrows(
                AccessDeniedException.class,
                () -> interceptor.preSend(
                        createMessage(accessor),
                        channel
                )
        );
    }
}
