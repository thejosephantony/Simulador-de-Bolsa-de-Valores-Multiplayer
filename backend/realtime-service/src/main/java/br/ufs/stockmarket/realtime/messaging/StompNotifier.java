package br.ufs.stockmarket.realtime.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

/**
 * Encapsula o envio de notificações via STOMP para os canais definidos no plano da Parte 2.
 *
 * <h3>Canais públicos (topic):</h3>
 * <ul>
 *   <li>{@code /topic/market}              — atualizações gerais (book.changed sem ativo específico)</li>
 *   <li>{@code /topic/orderbook/{assetId}} — book.changed por ativo</li>
 *   <li>{@code /topic/trades/{assetId}}    — trade.executed por ativo</li>
 * </ul>
 *
 * <h3>Canais privados (user queue):</h3>
 * <ul>
 *   <li>{@code /user/{userId}/queue/orders}    — order.changed do investidor</li>
 *   <li>{@code /user/{userId}/queue/portfolio} — portfolio.changed do investidor</li>
 * </ul>
 */
@Component
public class StompNotifier {

    private static final Logger log = LoggerFactory.getLogger(StompNotifier.class);

    private final SimpMessagingTemplate template;

    public StompNotifier(SimpMessagingTemplate template) {
        this.template = template;
    }

    // -------------------------------------------------------------------------
    // Canais públicos
    // -------------------------------------------------------------------------

    /**
     * Publica em {@code /topic/market} — invalidação geral do mercado.
     * Usado quando o evento book.changed não contém assetId.
     */
    public void notifyMarket(Object payload) {
        log.debug("STOMP → /topic/market : {}", payload);
        template.convertAndSend("/topic/market", payload);
    }

    /**
     * Publica em {@code /topic/orderbook/{assetId}} — livro de ofertas por ativo.
     */
    public void notifyOrderBook(String assetId, Object payload) {
        String dest = "/topic/orderbook/" + assetId;
        log.debug("STOMP → {} : {}", dest, payload);
        template.convertAndSend(dest, payload);
    }

    /**
     * Publica em {@code /topic/trades/{assetId}} — negociação pública por ativo.
     */
    public void notifyTrades(String assetId, Object payload) {
        String dest = "/topic/trades/" + assetId;
        log.debug("STOMP → {} : {}", dest, payload);
        template.convertAndSend(dest, payload);
    }

    // -------------------------------------------------------------------------
    // Canais privados (entrega exclusiva ao investidor)
    // -------------------------------------------------------------------------

    /**
     * Publica em {@code /user/{userId}/queue/orders} — atualização de ordem individual.
     *
     * <p>O Spring Messaging roteia a mensagem exclusivamente para as sessões
     * associadas a {@code userId}; outros investidores conectados não recebem.
     */
    public void notifyUserOrders(String userId, Object payload) {
        log.debug("STOMP → /user/{}/queue/orders : {}", userId, payload);
        template.convertAndSendToUser(userId, "/queue/orders", payload);
    }

    /**
     * Publica em {@code /user/{userId}/queue/portfolio} — invalidação de carteira individual.
     */
    public void notifyUserPortfolio(String userId, Object payload) {
        log.debug("STOMP → /user/{}/queue/portfolio : {}", userId, payload);
        template.convertAndSendToUser(userId, "/queue/portfolio", payload);
    }
}
