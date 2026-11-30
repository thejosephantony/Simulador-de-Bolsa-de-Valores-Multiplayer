package br.ufs.stockmarket.realtime.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * Configura a infraestrutura WebSocket/STOMP do Realtime Service.
 *
 * <p>Canais públicos (topic):
 * <ul>
 *   <li>{@code /topic/market}             — atualizações gerais do mercado</li>
 *   <li>{@code /topic/orderbook/{assetId}}— livro de ofertas por ativo</li>
 *   <li>{@code /topic/trades/{assetId}}   — negociações públicas por ativo</li>
 * </ul>
 *
 * <p>Canais privados (user queue):
 * <ul>
 *   <li>{@code /user/queue/orders}    — atualizações de ordens do investidor</li>
 *   <li>{@code /user/queue/portfolio} — atualizações de carteira do investidor</li>
 * </ul>
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final WebSocketAuthChannelInterceptor authInterceptor;

    public WebSocketConfig(WebSocketAuthChannelInterceptor authInterceptor) {
        this.authInterceptor = authInterceptor;
    }

    @Value("${security.cors.allowed-origin:http://localhost:5173}")
    private String allowedOrigin;

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws-native").setAllowedOrigins(allowedOrigin);
        registry.addEndpoint("/ws")
                .setAllowedOrigins(allowedOrigin)
                .withSockJS();
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(authInterceptor);
    }

    @Override
    public void configureClientOutboundChannel(ChannelRegistration registration) {
        registration.interceptors(authInterceptor.outboundGuard());
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // Destinos que o servidor processa (enviados pelo cliente)
        registry.setApplicationDestinationPrefixes("/app");

        // Prefixo de destinos individuais (mensagens privadas)
        registry.setUserDestinationPrefix("/user");

        // Broker simples em memória para tópicos públicos e filas privadas
        registry.enableSimpleBroker("/topic", "/queue");
    }
}
