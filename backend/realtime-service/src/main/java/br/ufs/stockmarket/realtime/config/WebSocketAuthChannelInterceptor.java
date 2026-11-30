package br.ufs.stockmarket.realtime.config;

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

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class WebSocketAuthChannelInterceptor implements ChannelInterceptor {
    private final JwtDecoder decoder;
    private record Session(String userId, Instant expiresAt) {}
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();

    public WebSocketAuthChannelInterceptor(JwtDecoder decoder) {
        this.decoder = decoder;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor headers = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (headers == null) {
            throw new AccessDeniedException("Mensagem STOMP inválida.");
        }
        StompCommand command = headers.getCommand();
        if (command == StompCommand.DISCONNECT || headers.getMessageType() == SimpMessageType.HEARTBEAT) {
            return message;
        }

        if (command == StompCommand.CONNECT || command == StompCommand.STOMP) {
            List<String> values = headers.getNativeHeader("Authorization");
            if (values == null || values.size() != 1 || !values.getFirst().startsWith("Bearer ")) {
                throw new AccessDeniedException("Autenticação STOMP obrigatória.");
            }
            try {
                Jwt jwt = decoder.decode(values.getFirst().substring(7));
                String userId = UUID.fromString(jwt.getSubject()).toString();
                Instant expiration = jwt.getExpiresAt();
                if (expiration == null || !expiration.isAfter(Instant.now()) || headers.getSessionId() == null) {
                    throw new AccessDeniedException("Sessão inválida ou expirada.");
                }
                headers.setUser(new JwtAuthenticationToken(jwt, List.of(), userId));
                sessions.put(headers.getSessionId(), new Session(userId, expiration));
                headers.removeNativeHeader("Authorization");
                return message;
            } catch (JwtException | IllegalArgumentException ex) {
                throw new AccessDeniedException("Token inválido.");
            }
        }

        if (!(headers.getUser() instanceof JwtAuthenticationToken authentication)
                || authentication.getToken().getExpiresAt() == null
                || !authentication.getToken().getExpiresAt().isAfter(Instant.now())) {
            throw new AccessDeniedException("Sessão inválida ou expirada.");
        }

        if (command == StompCommand.SUBSCRIBE && allowedDestination(headers.getDestination())) {
            return message;
        }
        if (command == StompCommand.UNSUBSCRIBE) {
            return message;
        }
        // O cliente envia ordens pela API REST, nunca pelo broker STOMP.
        throw new AccessDeniedException("Operação STOMP não permitida.");
    }

    static boolean allowedDestination(String destination) {
        return destination != null && (
                destination.equals("/topic/market")
                || destination.equals("/user/queue/orders")
                || destination.equals("/user/queue/portfolio")
                || destination.matches("/topic/(orderbook|trades)/[A-Za-z0-9_-]+"));
    }

    // Bloqueia notificações para sessões expiradas mesmo sem novos comandos do cliente.
    public ChannelInterceptor outboundGuard() {
        return new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                if (SimpMessageHeaderAccessor.getMessageType(message.getHeaders()) != SimpMessageType.MESSAGE) {
                    return message;
                }
                String sessionId = SimpMessageHeaderAccessor.getSessionId(message.getHeaders());
                Session session = sessionId == null ? null : sessions.get(sessionId);
                return session != null && session.expiresAt().isAfter(Instant.now()) ? message : null;
            }
        };
    }

    public long connectedInvestors() {
        Instant now = Instant.now();
        return sessions.values().stream()
                .filter(session -> session.expiresAt().isAfter(now))
                .map(Session::userId)
                .distinct()
                .count();
    }

    @EventListener
    public void disconnected(SessionDisconnectEvent event) {
        sessions.remove(event.getSessionId());
    }
}
