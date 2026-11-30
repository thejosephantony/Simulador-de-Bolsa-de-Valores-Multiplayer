package br.ufs.stockmarket.realtime.config;

import br.ufs.stockmarket.realtime.controller.PresenceController;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.user.SimpSession;
import org.springframework.messaging.simp.user.SimpUser;
import org.springframework.messaging.simp.user.SimpUserRegistry;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PresenceControllerTest {

    @Test
    void deveContarInvestidorComMultiplasSessoesUmaVez() {

        SimpUserRegistry registry = mock(SimpUserRegistry.class);

        WebSocketAuthChannelInterceptor interceptor =
                mock(WebSocketAuthChannelInterceptor.class);

        SimpUser user = mock(SimpUser.class);

        SimpSession first = mock(SimpSession.class);
        SimpSession second = mock(SimpSession.class);

        when(first.getId()).thenReturn("session-1");
        when(second.getId()).thenReturn("session-2");

        when(user.getSessions()).thenReturn(Set.of(first, second));

        when(registry.getUsers()).thenReturn(Set.of(user));

        when(interceptor.isSessionActive("session-1"))
                .thenReturn(true);

        when(interceptor.isSessionActive("session-2"))
                .thenReturn(true);

        PresenceController controller =
                new PresenceController(registry, interceptor);

        assertEquals(
                1L,
                controller.getPresence().onlineInvestors()
        );
    }

    @Test
    void naoDeveContarInvestidorComSessaoExpirada() {

        SimpUserRegistry registry = mock(SimpUserRegistry.class);

        WebSocketAuthChannelInterceptor interceptor =
                mock(WebSocketAuthChannelInterceptor.class);

        SimpUser user = mock(SimpUser.class);
        SimpSession session = mock(SimpSession.class);

        when(session.getId()).thenReturn("expired");

        when(user.getSessions()).thenReturn(Set.of(session));

        when(registry.getUsers()).thenReturn(Set.of(user));

        when(interceptor.isSessionActive("expired"))
                .thenReturn(false);

        PresenceController controller =
                new PresenceController(registry, interceptor);

        assertEquals(
                0L,
                controller.getPresence().onlineInvestors()
        );
    }

    @Test
    void deveRetornarZeroSemInvestidoresConectados() {

        SimpUserRegistry registry = mock(SimpUserRegistry.class);

        WebSocketAuthChannelInterceptor interceptor =
                mock(WebSocketAuthChannelInterceptor.class);

        when(registry.getUsers()).thenReturn(Set.of());

        PresenceController controller =
                new PresenceController(registry, interceptor);

        assertEquals(
                0L,
                controller.getPresence().onlineInvestors()
        );
    }
}