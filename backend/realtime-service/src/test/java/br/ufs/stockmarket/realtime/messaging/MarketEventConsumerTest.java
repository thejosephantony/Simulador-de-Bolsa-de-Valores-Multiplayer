package br.ufs.stockmarket.realtime.messaging;

import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.mockito.Mockito.*;

class MarketEventConsumerTest {

    private final String eventId =
            UUID.randomUUID().toString();

    private final String userId =
            UUID.randomUUID().toString();

    private StompNotifier notifier;
    private Channel channel;

    private MarketEventConsumer.RetryPause pause;

    private MarketEventConsumer consumer;

    @BeforeEach
    void setUp() {

        notifier = mock(StompNotifier.class);
        channel = mock(Channel.class);

        pause = mock(MarketEventConsumer.RetryPause.class);

        consumer = new MarketEventConsumer(notifier, pause);
    }

    private Message raw(String json, String messageId, long tag) {

        MessageProperties properties = new MessageProperties();

        properties.setMessageId(messageId);
        properties.setDeliveryTag(tag);
        properties.setContentType("application/json");

        return new Message(
                json.getBytes(StandardCharsets.UTF_8),
                properties
        );
    }

    private String envelope(String type, String recipient) {

        String user = recipient == null
                ? "null"
                : "\"" + recipient + "\"";

        return """
                {
                  "eventId": "%s",
                  "type": "%s",
                  "version": 1,
                  "assetId": "asset-1",
                  "sequence": 1,
                  "timestamp": "2026-11-30T12:00:00Z",
                  "correlationId": null,
                  "userId": %s,
                  "data": {}
                }
                """.formatted(eventId, type, user);
    }

    @Test
    void deveProcessarEventoPublico() throws Exception {

        consumer.onEvent(
                raw(envelope("book.changed", null), eventId, 1L),
                channel
        );

        verify(notifier).notifyMarket(any());

        verify(notifier).notifyOrderBook(
                eq("asset-1"),
                any()
        );

        verify(channel).basicAck(1L, false);
    }

    @Test
    void deveProcessarEventoPrivadoSomenteParaDestinatario()
            throws Exception {

        consumer.onEvent(
                raw(envelope("order.changed", userId), eventId, 1L),
                channel
        );

        verify(notifier).notifyUserOrders(
                eq(userId),
                any()
        );

        verifyNoMoreInteractions(notifier);

        verify(channel).basicAck(1L, false);
    }

    @Test
    void deveIgnorarDuplicataAposSucesso() throws Exception {

        String json = envelope("book.changed", null);

        consumer.onEvent(raw(json, eventId, 1L), channel);

        consumer.onEvent(raw(json, eventId, 2L), channel);

        verify(notifier, times(1)).notifyMarket(any());

        verify(channel).basicAck(1L, false);
        verify(channel).basicAck(2L, false);
    }

    @Test
    void deveRejeitarJsonInvalidoSemRetry() throws Exception {

        consumer.onEvent(
                raw("{invalid", eventId, 1L),
                channel
        );

        verify(channel).basicNack(1L, false, false);

        verifyNoInteractions(notifier, pause);
    }

    @Test
    void deveRejeitarTipoDesconhecido() throws Exception {

        consumer.onEvent(
                raw(envelope("unknown", null), eventId, 1L),
                channel
        );

        verify(channel).basicNack(1L, false, false);

        verifyNoInteractions(notifier, pause);
    }

    @Test
    void deveRejeitarEventoPrivadoSemUsuario() throws Exception {

        consumer.onEvent(
                raw(envelope("portfolio.changed", null), eventId, 1L),
                channel
        );

        verify(channel).basicNack(1L, false, false);

        verifyNoInteractions(notifier, pause);
    }

    @Test
    void deveRecuperarFalhaTemporaria() throws Exception {

        doThrow(new IllegalStateException("Falha temporaria"))
                .doNothing()
                .when(notifier).notifyMarket(any());

        consumer.onEvent(
                raw(envelope("book.changed", null), eventId, 1L),
                channel
        );

        verify(notifier, times(2)).notifyMarket(any());

        verify(pause).pause(1000L);

        verify(channel).basicAck(1L, false);
    }

    @Test
    void deveRejeitarAposTresTentativasSemMarcarComoProcessado()
            throws Exception {

        doThrow(new IllegalStateException("Falha"))
                .when(notifier).notifyMarket(any());

        String json = envelope("book.changed", null);

        consumer.onEvent(raw(json, eventId, 1L), channel);

        verify(notifier, times(3)).notifyMarket(any());

        verify(pause).pause(1000L);
        verify(pause).pause(2000L);

        verify(channel).basicNack(1L, false, false);

        verify(channel, never()).basicAck(1L, false);

        doNothing().when(notifier).notifyMarket(any());

        consumer.onEvent(raw(json, eventId, 2L), channel);

        verify(notifier, times(4)).notifyMarket(any());

        verify(channel).basicAck(2L, false);
    }
}