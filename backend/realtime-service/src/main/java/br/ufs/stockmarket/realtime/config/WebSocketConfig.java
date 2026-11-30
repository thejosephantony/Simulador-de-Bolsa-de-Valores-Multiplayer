package br.ufs.stockmarket.realtime.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig
        implements WebSocketMessageBrokerConfigurer {

    private final WebSocketAuthChannelInterceptor authInterceptor;
    private final TaskScheduler heartbeatScheduler;

    @Value("${security.cors.allowed-origin:http://localhost:5173}")
    private String allowedOrigin;

    public WebSocketConfig(
            WebSocketAuthChannelInterceptor authInterceptor,
            @Qualifier("realtimeHeartbeatScheduler")
            TaskScheduler heartbeatScheduler
    ) {
        this.authInterceptor = authInterceptor;
        this.heartbeatScheduler = heartbeatScheduler;
    }

    @Bean
    public static ThreadPoolTaskScheduler realtimeHeartbeatScheduler() {

        ThreadPoolTaskScheduler scheduler =
                new ThreadPoolTaskScheduler();

        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("realtime-heartbeat-");
        scheduler.setRemoveOnCancelPolicy(true);

        return scheduler;
    }

    @Override
    public void registerStompEndpoints(
            StompEndpointRegistry registry
    ) {
        registry.addEndpoint("/ws")
                .setAllowedOrigins(allowedOrigin)
                .withSockJS();
    }

    @Override
    public void configureClientInboundChannel(
            ChannelRegistration registration
    ) {
        registration.interceptors(authInterceptor);
    }

    @Override
    public void configureClientOutboundChannel(
            ChannelRegistration registration
    ) {
        registration.interceptors(
                authInterceptor.outboundInterceptor()
        );
    }

    @Override
    public void configureMessageBroker(
            MessageBrokerRegistry registry
    ) {

        registry.setApplicationDestinationPrefixes("/app");

        registry.setUserDestinationPrefix("/user");

        registry.enableSimpleBroker("/topic", "/queue")
                .setTaskScheduler(heartbeatScheduler)
                .setHeartbeatValue(
                        new long[]{10000, 10000}
                );
    }
}