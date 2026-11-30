package br.ufs.stockmarket.realtime.api;

import br.ufs.stockmarket.realtime.config.WebSocketAuthChannelInterceptor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class PresenceController {
    private final WebSocketAuthChannelInterceptor sessions;

    public PresenceController(WebSocketAuthChannelInterceptor sessions) {
        this.sessions = sessions;
    }

    @GetMapping("/api/v1/realtime/presence")
    public Map<String, Long> presence() {
        return Map.of("connectedInvestors", sessions.connectedInvestors());
    }
}
