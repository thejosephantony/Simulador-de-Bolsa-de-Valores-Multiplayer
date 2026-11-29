package br.ufs.stockmarket.realtime.config;

import org.springframework.amqp.core.AcknowledgeMode;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuração de mensageria AMQP do Realtime Service.
 *
 * <p>Este serviço é <strong>apenas consumidor</strong>: a exchange {@code market.events},
 * a fila {@code market.realtime.events} e os bindings {@code market.public.#} /
 * {@code market.private.#} são declarados pelo Market Service e não devem ser
 * redeclarados aqui para evitar conflitos de configuração.
 *
 * <p>Configuração de retry/DLQ: a ser alinhada com Jeferson (responsável pela
 * infraestrutura). Por ora, mensagens com falha não são recolocadas na fila
 * (requeueRejected = false) para evitar loop de reentrega.
 */
@Configuration
public class RealtimeMessagingConfig {

    /**
     * Converte mensagens AMQP de/para JSON usando Jackson.
     * Usado tanto pelo {@link RabbitTemplate} quanto pelo listener container.
     */
    @Bean
    MessageConverter jacksonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    /**
     * Factory do listener container com ack manual e sem requeue em caso de erro.
     * Permite que o consumidor trate cada mensagem individualmente e decida
     * entre ack e nack sem requeue.
     */
    @Bean
    SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory,
            MessageConverter messageConverter) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(messageConverter);
        factory.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        // Sem requeue para evitar loop em mensagens inválidas/irrecuperáveis
        factory.setDefaultRequeueRejected(false);
        return factory;
    }
}
