package br.ufs.stockmarket.realtime.messaging;

import com.rabbitmq.client.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Consumidor AMQP da fila {@code market.realtime.events}.
 *
 * <p>Responsabilidades:
 * <ol>
 *   <li>Receber eventos do Market Service via RabbitMQ.</li>
 *   <li>Deduplicar por {@code eventId} usando cache LRU em memória (sem dependência extra).</li>
 *   <li>Rotear cada evento ao canal STOMP correspondente via {@link StompNotifier}.</li>
 *   <li>Tratar mensagens inválidas com log + nack sem requeue (evita loop).</li>
 *   <li>Garantir que eventos privados só sejam entregues ao {@code userId} destinatário.</li>
 * </ol>
 *
 * <p>Este consumidor <strong>não altera</strong> ordens, saldos ou carteiras — apenas
 * encaminha notificações de invalidação de cache para os clientes WebSocket.
 *
 * <p>DLQ e política de retry devem ser acordados com Jeferson (responsável pela infra).
 */
@Component
public class MarketEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(MarketEventConsumer.class);

    /** Capacidade do cache de deduplicação (eventIds vistos recentemente). */
    private static final int DEDUP_CACHE_SIZE = 2048;

    /**
     * Cache LRU em memória para deduplicação de {@code eventId}.
     * Remove o entry mais antigo quando ultrapassa {@link #DEDUP_CACHE_SIZE}.
     */
    private final Map<UUID, Boolean> seenEventIds = Collections.synchronizedMap(
            new LinkedHashMap<>(DEDUP_CACHE_SIZE, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<UUID, Boolean> eldest) {
                    return size() > DEDUP_CACHE_SIZE;
                }
            }
    );

    private final StompNotifier notifier;

    public MarketEventConsumer(StompNotifier notifier) {
        this.notifier = notifier;
    }

    // -------------------------------------------------------------------------
    // Listener principal
    // -------------------------------------------------------------------------

    /**
     * Consome eventos da fila {@code market.realtime.events} com ack manual.
     *
     * <p>A fila, a exchange e os bindings são declarados pelo Market Service
     * — este consumer apenas se conecta a uma fila já existente.
     */
    @RabbitListener(queues = "market.realtime.events", containerFactory = "rabbitListenerContainerFactory")
    public void onEvent(OutboxEventEnvelope event,
                        Channel channel,
                        @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) throws IOException {

        // --- Validação básica do envelope ---
        if (event == null || event.eventId() == null || event.type() == null) {
            log.warn("Mensagem inválida recebida (envelope nulo ou sem eventId/type). Descartando (nack sem requeue).");
            channel.basicNack(deliveryTag, false, false);
            return;
        }

        // --- Deduplicação ---
        if (seenEventIds.putIfAbsent(event.eventId(), Boolean.TRUE) != null) {
            log.debug("Evento duplicado ignorado: eventId={} type={}", event.eventId(), event.type());
            channel.basicAck(deliveryTag, false);
            return;
        }

        log.info("Evento recebido: eventId={} type={} assetId={} userId={}",
                event.eventId(), event.type(), event.assetId(), event.userId());

        try {
            route(event);
            channel.basicAck(deliveryTag, false);
        } catch (Exception ex) {
            log.error("Erro ao processar eventId={} type={}: {}", event.eventId(), event.type(), ex.getMessage(), ex);
            // Nack sem requeue — evita loop; DLQ a ser configurada por Jeferson
            channel.basicNack(deliveryTag, false, false);
        }
    }

    // -------------------------------------------------------------------------
    // Roteamento por tipo de evento
    // -------------------------------------------------------------------------

    private void route(OutboxEventEnvelope event) {
        if (event.isBookChanged()) {
            handleBookChanged(event);
        } else if (event.isTradeExecuted()) {
            handleTradeExecuted(event);
        } else if (event.isOrderChanged()) {
            handleOrderChanged(event);
        } else if (event.isPortfolioChanged()) {
            handlePortfolioChanged(event);
        } else {
            log.warn("Tipo de evento desconhecido: {} (eventId={}). Ignorando.", event.type(), event.eventId());
        }
    }

    // -------------------------------------------------------------------------
    // Handlers por tipo
    // -------------------------------------------------------------------------

    /**
     * book.changed → público.
     * Notifica o canal geral do mercado e, se houver assetId, o canal específico do livro.
     * Payload é um objeto de invalidação; clientes devem reconsultar o estado via REST.
     */
    private void handleBookChanged(OutboxEventEnvelope event) {
        InvalidationPayload payload = InvalidationPayload.of(event);

        // Canal geral sempre recebe
        notifier.notifyMarket(payload);

        // Canal específico por ativo, se disponível
        if (event.assetId() != null && !event.assetId().isBlank()) {
            notifier.notifyOrderBook(event.assetId(), payload);
        }
    }

    /**
     * trade.executed → público.
     * Notifica o canal de negociações do ativo. Requer assetId no envelope.
     */
    private void handleTradeExecuted(OutboxEventEnvelope event) {
        if (event.assetId() == null || event.assetId().isBlank()) {
            log.warn("trade.executed sem assetId (eventId={}). Canal /topic/market notificado como fallback.", event.eventId());
            notifier.notifyMarket(InvalidationPayload.of(event));
            return;
        }
        // Encaminha o data do evento diretamente (tradeId, price, quantity, executedAt)
        notifier.notifyTrades(event.assetId(), event.data());
        // Notifica também o canal geral para clientes que monitoram todo o mercado
        notifier.notifyMarket(InvalidationPayload.of(event));
    }

    /**
     * order.changed → privado (somente para o investidor dono da ordem).
     * Requer userId no envelope; descarta sem requeue se ausente.
     */
    private void handleOrderChanged(OutboxEventEnvelope event) {
        if (!event.isPrivate()) {
            log.warn("order.changed sem userId (eventId={}). Descartando para evitar vazamento.", event.eventId());
            return;
        }
        // Encaminha o data do evento diretamente (orderId, side, status, price, quantity, etc.)
        notifier.notifyUserOrders(event.userId(), event.data());
    }

    /**
     * portfolio.changed → privado (somente para o investidor).
     * Requer userId; payload é vazio — cliente deve reconsultar carteira via REST.
     */
    private void handlePortfolioChanged(OutboxEventEnvelope event) {
        if (!event.isPrivate()) {
            log.warn("portfolio.changed sem userId (eventId={}). Descartando.", event.eventId());
            return;
        }
        notifier.notifyUserPortfolio(event.userId(), InvalidationPayload.of(event));
    }

    // -------------------------------------------------------------------------
    // Payload de invalidação
    // -------------------------------------------------------------------------

    /**
     * Payload mínimo enviado ao cliente para eventos de invalidação de cache
     * (book.changed, portfolio.changed).
     * O cliente deve reconsultar o estado atual via REST ao receber este payload.
     */
    public record InvalidationPayload(String eventId, String type, String assetId, String timestamp) {
        static InvalidationPayload of(OutboxEventEnvelope e) {
            return new InvalidationPayload(
                    e.eventId() != null ? e.eventId().toString() : null,
                    e.type(),
                    e.assetId(),
                    e.timestamp() != null ? e.timestamp().toString() : null
            );
        }
    }
}
