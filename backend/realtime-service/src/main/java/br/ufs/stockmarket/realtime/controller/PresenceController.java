package br.ufs.stockmarket.realtime.controller;

import br.ufs.stockmarket.realtime.config.WebSocketAuthChannelInterceptor;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/presence")
public class PresenceController {

    private final SimpUserRegistry userRegistry;

    private final WebSocketAuthChannelInterceptor authInterceptor;

    public PresenceController(
            SimpUserRegistry userRegistry,
            WebSocketAuthChannelInterceptor authInterceptor
    ) {
        this.userRegistry = userRegistry;
        this.authInterceptor = authInterceptor;
    }

    @GetMapping
    public PresenceResponse getPresence() {

        long onlineInvestors = userRegistry.getUsers()
                .stream()
                .filter(user -> user.getSessions()
                        .stream()
                        .anyMatch(session ->
                                authInterceptor.isSessionActive(
                                        session.getId()
                                )
                        )
                )
                .count();

        return new PresenceResponse(onlineInvestors);
    }

    public record PresenceResponse(long onlineInvestors) {
    }
}