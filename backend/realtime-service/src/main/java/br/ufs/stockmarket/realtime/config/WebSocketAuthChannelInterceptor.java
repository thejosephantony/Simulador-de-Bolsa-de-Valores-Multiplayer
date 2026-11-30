package br.ufs.stockmarket.realtime.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class WebSocketAuthChannelInterceptor implements ChannelInterceptor {

    private final JwtDecoder jwtDecoder;
    private final Clock clock;

    private final Map<String, Instant> sessions =
            new ConcurrentHashMap<>();

    @Autowired
    public WebSocketAuthChannelInterceptor(JwtDecoder jwtDecoder) {
        this(jwtDecoder, Clock.systemUTC());
    }

    WebSocketAuthChannelInterceptor(JwtDecoder jwtDecoder, Clock clock) {
        this.jwtDecoder = jwtDecoder;
        this.clock = clock;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {

        StompHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(
                        message, StompHeaderAccessor.class
                );

        if (accessor == null) {
            throw new AccessDeniedException("Mensagem STOMP invalida.");
        }

        StompCommand command = accessor.getCommand();

        if (command == StompCommand.DISCONNECT) {
            removeSession(accessor.getSessionId());
            return message;
        }

        if (accessor.getMessageType() == SimpMessageType.HEARTBEAT) {
            return message;
        }

        if (command == StompCommand.CONNECT
                || command == StompCommand.STOMP) {

            authenticate(accessor);
            return message;
        }

        validateAuthentication(accessor);

        if (command == StompCommand.SUBSCRIBE) {

            if (!isAllowedDestination(accessor.getDestination())) {
                throw new AccessDeniedException(
                        "Inscricao neste canal nao permitida."
                );
            }

            return message;
        }

        if (command == StompCommand.UNSUBSCRIBE) {
            return message;
        }

        throw new AccessDeniedException(
                "Operacao STOMP nao permitida."
        );
    }

    private void authenticate(StompHeaderAccessor accessor) {

        List<String> headers =
                accessor.getNativeHeader("Authorization");

        if (headers == null || headers.size() != 1) {
            throw new AccessDeniedException(
                    "Token de autenticacao obrigatorio."
            );
        }

        String authorization = headers.getFirst();

        if (!authorization.startsWith("Bearer ")) {
            throw new AccessDeniedException(
                    "Formato de autenticacao invalido."
            );
        }

        String token = authorization.substring(7).trim();

        if (token.isEmpty()) {
            throw new AccessDeniedException("Token vazio.");
        }

        try {
            Jwt jwt = jwtDecoder.decode(token);
            Instant expiration = jwt.getExpiresAt();

            if (expiration == null
                    || !expiration.isAfter(Instant.now(clock))) {
                throw new AccessDeniedException("Token expirado.");
            }

            if (jwt.getSubject() == null) {
                throw new AccessDeniedException("Usuario invalido.");
            }

            String userId =
                    UUID.fromString(jwt.getSubject()).toString();

            String sessionId = accessor.getSessionId();

            if (sessionId == null || sessionId.isBlank()) {
                throw new AccessDeniedException("Sessao invalida.");
            }

            JwtAuthenticationToken authentication =
                    new JwtAuthenticationToken(
                            jwt, List.of(), userId
                    );

            if (sessions.putIfAbsent(sessionId, expiration) != null) {
                throw new AccessDeniedException(
                        "Sessao ja autenticada."
                );
            }

            accessor.setUser(authentication);
            accessor.removeNativeHeader("Authorization");

        } catch (JwtException | IllegalArgumentException exception) {
            throw new AccessDeniedException(
                    "Token de autenticacao invalido."
            );
        }
    }

    private void validateAuthentication(
            StompHeaderAccessor accessor
    ) {

        if (!(accessor.getUser()
                instanceof JwtAuthenticationToken authentication)) {
            throw new AccessDeniedException(
                    "Investidor nao autenticado."
            );
        }

        Instant expiration =
                authentication.getToken().getExpiresAt();

        if (expiration == null
                || !expiration.isAfter(Instant.now(clock))) {
            throw new AccessDeniedException("Sessao expirada.");
        }
    }

    private boolean isAllowedDestination(String destination) {

        if (destination == null) {
            return false;
        }

        return destination.equals("/topic/market")
                || destination.equals("/user/queue/orders")
                || destination.equals("/user/queue/portfolio")
                || destination.matches(
                        "/topic/orderbook/[A-Za-z0-9_-]+"
                )
                || destination.matches(
                        "/topic/trades/[A-Za-z0-9_-]+"
                );
    }

    public ChannelInterceptor outboundInterceptor() {

        return new ChannelInterceptor() {

            @Override
            public Message<?> preSend(
                    Message<?> message,
                    MessageChannel channel
            ) {

                SimpMessageType type =
                        SimpMessageHeaderAccessor.getMessageType(
                                message.getHeaders()
                        );

                if (type != SimpMessageType.MESSAGE) {
                    return message;
                }

                String sessionId =
                        SimpMessageHeaderAccessor.getSessionId(
                                message.getHeaders()
                        );

                if (sessionId == null) {
                    return null;
                }

                Instant expiration = sessions.get(sessionId);

                if (expiration == null
                        || !expiration.isAfter(Instant.now(clock))) {
                    return null;
                }

                return message;
            }
        };
    }

    @EventListener
    public void handleDisconnect(SessionDisconnectEvent event) {
        removeSession(event.getSessionId());
    }

    public boolean isSessionActive(String sessionId) {

        if (sessionId == null) {
            return false;
        }

        Instant expiration = sessions.get(sessionId);

        return expiration != null
                && expiration.isAfter(Instant.now(clock));
    }

    private void removeSession(String sessionId) {
        if (sessionId != null) {
            sessions.remove(sessionId);
        }
    }
}