package br.ufs.stockmarket.realtime.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

/**
 * Envelope dos eventos publicados pelo Market Service na fila {@code market.realtime.events}.
 *
 * <p>Contrato definido em {@code docs/events/market-outbox.md}:
 * <ul>
 *   <li>{@code eventId}       — UUID único; usado para deduplicação.</li>
 *   <li>{@code type}          — tipo do evento: {@code order.changed}, {@code portfolio.changed},
 *                               {@code book.changed}, {@code trade.executed}.</li>
 *   <li>{@code version}       — versão do contrato (atualmente 1).</li>
 *   <li>{@code assetId}       — ID do ativo; {@code null} em eventos sem ativo específico.</li>
 *   <li>{@code sequence}      — sequência global no banco (pode ter lacunas).</li>
 *   <li>{@code timestamp}     — instante UTC ISO-8601 da ocorrência.</li>
 *   <li>{@code correlationId} — UUID da ordem que disparou (somente eventos privados).</li>
 *   <li>{@code userId}        — ID do investidor destinatário (somente eventos privados).</li>
 *   <li>{@code data}          — payload específico do tipo; pode ser {@code {}} (objeto vazio).</li>
 * </ul>
 *
 * <p>Campos desconhecidos são ignorados para manter compatibilidade com versões futuras
 * do contrato.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OutboxEventEnvelope(
        UUID eventId,
        String type,
        Integer version,
        String assetId,
        Long sequence,
        Instant timestamp,
        UUID correlationId,
        String userId,
        JsonNode data
) {
    // --- Helpers de tipo ---

    public boolean isOrderChanged() {
        return "order.changed".equals(type);
    }

    public boolean isPortfolioChanged() {
        return "portfolio.changed".equals(type);
    }

    public boolean isBookChanged() {
        return "book.changed".equals(type);
    }

    public boolean isTradeExecuted() {
        return "trade.executed".equals(type);
    }

    /** Retorna {@code true} se o evento é de escopo privado (tem {@code userId}). */
    public boolean isPrivate() {
        return userId != null && !userId.isBlank();
    }
}
