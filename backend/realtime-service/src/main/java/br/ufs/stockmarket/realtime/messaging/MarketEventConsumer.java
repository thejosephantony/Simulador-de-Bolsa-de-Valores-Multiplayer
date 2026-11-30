package br.ufs.stockmarket.realtime.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
public class MarketEventConsumer {

    private static final Logger log =
            LoggerFactory.getLogger(MarketEventConsumer.class);

    private static final int CACHE_SIZE = 2048;
    private static final int MAX_ATTEMPTS = 3;

    private static final Set<String> TYPES = Set.of(
            "book.changed",
            "trade.executed",
            "order.changed",
            "portfolio.changed"
    );

    private final ObjectMapper mapper = new ObjectMapper();

    private final StompNotifier notifier;
    private final RetryPause retryPause;
    private final MeterRegistry meterRegistry;

    private final Map<UUID, Boolean> processedEvents =
            new LinkedHashMap<>(CACHE_SIZE, 0.75f, true) {

                @Override
                protected boolean removeEldestEntry(
                        Map.Entry<UUID, Boolean> eldest
                ) {
                    return size() > CACHE_SIZE;
                }
            };

    @FunctionalInterface
    interface RetryPause {

        void pause(long milliseconds)
                throws InterruptedException;
    }

    @Autowired
    public MarketEventConsumer(
            StompNotifier notifier,
            MeterRegistry meterRegistry
    ) {
        this(notifier, Thread::sleep, meterRegistry);
    }

    MarketEventConsumer(
            StompNotifier notifier,
            RetryPause retryPause
    ) {
        this(notifier, retryPause, new SimpleMeterRegistry());
    }

    MarketEventConsumer(
            StompNotifier notifier,
            RetryPause retryPause,
            MeterRegistry meterRegistry
    ) {
        this.notifier = notifier;
        this.retryPause = retryPause;
        this.meterRegistry = meterRegistry;

        for (String result : List.of(
                "processed",
                "duplicate",
                "invalid",
                "retry",
                "dead_letter"
        )) {
            meterRegistry.counter(
                    "realtime.events",
                    "result",
                    result
            );
        }
    }

    private void recordResult(String result) {
        meterRegistry.counter(
                "realtime.events",
                "result",
                result
        ).increment();
    }

    @RabbitListener(
            queues = "market.realtime.events",
            containerFactory = "rabbitListenerContainerFactory"
    )
    public void onEvent(
            Message message,
            Channel channel
    ) throws IOException {

        long deliveryTag =
                message.getMessageProperties().getDeliveryTag();

        OutboxEventEnvelope event;

        try {

            event = parse(message);

        } catch (Exception exception) {

            recordResult("invalid");
            log.warn("realtime_invalid_event: {}",
                    exception.getClass().getSimpleName());

            channel.basicNack(deliveryTag, false, false);

            return;
        }

        if (processedEvents.get(event.eventId()) != null) {

            recordResult("duplicate");
            log.debug("realtime_duplicate eventId={}",
                    event.eventId());

            channel.basicAck(deliveryTag, false);

            return;
        }

        boolean processed = false;

        for (int attempt = 1;
             attempt <= MAX_ATTEMPTS;
             attempt++) {

            try {

                route(event);

                processed = true;

                break;

            } catch (RuntimeException exception) {

                log.warn(
                        "realtime_retry eventId={} attempt={}/{}",
                        event.eventId(),
                        attempt,
                        MAX_ATTEMPTS
                );

                if (attempt < MAX_ATTEMPTS) {
                    recordResult("retry");

                    try {

                        retryPause.pause(
                                1000L * (1L << (attempt - 1))
                        );

                    } catch (InterruptedException interrupted) {

                        Thread.currentThread().interrupt();

                        break;
                    }
                }
            }
        }

        if (!processed) {

            recordResult("dead_letter");
            log.error("realtime_dead_letter eventId={} type={}",
                    event.eventId(),
                    event.type());

            channel.basicNack(deliveryTag, false, false);

            return;
        }

        processedEvents.put(event.eventId(), Boolean.TRUE);

        channel.basicAck(deliveryTag, false);

        recordResult("processed");
        log.debug("realtime_processed eventId={} type={}",
                event.eventId(),
                event.type());
    }

    private OutboxEventEnvelope parse(Message message)
            throws IOException {

        JsonNode root = mapper.readTree(message.getBody());

        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException("Envelope invalido.");
        }

        UUID eventId = parseUuid(
                requiredText(root, "eventId")
        );

        String messageId =
                message.getMessageProperties().getMessageId();

        if (!eventId.toString().equals(messageId)) {
            throw new IllegalArgumentException("messageId invalido.");
        }

        String type = requiredText(root, "type");

        if (!TYPES.contains(type)) {
            throw new IllegalArgumentException("Tipo desconhecido.");
        }

        JsonNode version = root.path("version");

        if (!version.isIntegralNumber()
                || !version.canConvertToInt()
                || version.intValue() != 1) {
            throw new IllegalArgumentException("Versao invalida.");
        }

        JsonNode sequence = root.path("sequence");

        if (!sequence.isIntegralNumber()
                || !sequence.canConvertToLong()
                || sequence.longValue() <= 0) {
            throw new IllegalArgumentException("Sequencia invalida.");
        }

        Instant timestamp = Instant.parse(
                requiredText(root, "timestamp")
        );

        String assetId = optionalText(root, "assetId");
        String userId = optionalText(root, "userId");
        String correlation = optionalText(root, "correlationId");

        JsonNode data = root.get("data");

        if (data == null || !data.isObject()) {
            throw new IllegalArgumentException("Payload invalido.");
        }

        if (assetId != null
                && !assetId.matches("[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("Ativo invalido.");
        }

        boolean privateEvent =
                type.equals("order.changed")
                || type.equals("portfolio.changed");

        if (privateEvent) {

            if (userId == null) {
                throw new IllegalArgumentException(
                        "Evento privado sem destinatario."
                );
            }

            userId = parseUuid(userId).toString();

        } else if (userId != null || correlation != null) {

            throw new IllegalArgumentException(
                    "Evento publico possui campos privados."
            );
        }

        if (type.equals("trade.executed") && assetId == null) {
            throw new IllegalArgumentException(
                    "Negociacao sem ativo."
            );
        }

        return new OutboxEventEnvelope(
                eventId,
                type,
                version.intValue(),
                assetId,
                sequence.longValue(),
                timestamp,
                correlation == null ? null : parseUuid(correlation),
                userId,
                data
        );
    }

    private String requiredText(
            JsonNode root,
            String field
    ) {

        String value = optionalText(root, field);

        if (value == null) {
            throw new IllegalArgumentException(
                    "Campo obrigatorio ausente: " + field
            );
        }

        return value;
    }

    private String optionalText(
            JsonNode root,
            String field
    ) {

        JsonNode node = root.get(field);

        if (node == null || node.isNull()) {
            return null;
        }

        if (!node.isTextual() || node.asText().isBlank()) {
            throw new IllegalArgumentException(
                    "Campo invalido: " + field
            );
        }

        return node.asText();
    }

    private UUID parseUuid(String value) {

        UUID uuid = UUID.fromString(value);

        if (!uuid.toString().equalsIgnoreCase(value)) {
            throw new IllegalArgumentException("UUID invalido.");
        }

        return uuid;
    }

    private void route(OutboxEventEnvelope event) {

        InvalidationPayload payload =
                InvalidationPayload.of(event);

        switch (event.type()) {

            case "book.changed" -> {

                notifier.notifyMarket(payload);

                if (event.assetId() != null) {
                    notifier.notifyOrderBook(
                            event.assetId(),
                            payload
                    );
                }
            }

            case "trade.executed" -> {

                notifier.notifyTrades(
                        event.assetId(),
                        payload
                );

                notifier.notifyMarket(payload);
            }

            case "order.changed" ->
                    notifier.notifyUserOrders(
                            event.userId(),
                            payload
                    );

            case "portfolio.changed" ->
                    notifier.notifyUserPortfolio(
                            event.userId(),
                            payload
                    );

            default -> throw new IllegalArgumentException(
                    "Tipo nao suportado."
            );
        }
    }

    public record InvalidationPayload(
            String eventId,
            String type,
            String assetId,
            String timestamp
    ) {

        static InvalidationPayload of(OutboxEventEnvelope event) {

            return new InvalidationPayload(
                    event.eventId().toString(),
                    event.type(),
                    event.assetId(),
                    event.timestamp().toString()
            );
        }
    }
}