# Arquitetura, decisões e limites

## Organização

Monorepo com frontend React/TypeScript/Vite; cinco serviços Java 21/Spring Boot (Auth, Market, Portfolio, Agent, Realtime); módulo compartilhado `ledger-core`; PostgreSQL 16, RabbitMQ 3, Redis 7, Prometheus 3.1.0 e Grafana 11.4.0. Docker Compose orquestra serviços e volumes em uma máquina. Ver [diagramas](diagrams/arquitetura-sequencia.md).

| Componente | Responsabilidade |
|---|---|
| Auth | Cadastro/login, emissão de JWT e persistência de usuários |
| Market | Validação de ordens, prioridade preço-tempo, matching parcial/total, histórico e outbox |
| Portfolio | Consultas de saldo, posições e patrimônio |
| ledger-core | Reserva, liberação, liquidação financeira e posições; utilizado pelo Market e Portfolio |
| Agent | Investidores automatizados Market Maker e Momentum; operam pelas APIs Auth/Market/Portfolio |
| Realtime | Consumo AMQP e distribuição de eventos para clientes STOMP; alterações experimentais adicionam autenticação de sessão, presença e métricas |
| PostgreSQL | Estado persistente, transações e bloqueios |
| RabbitMQ | Exchange `market.events`, fila durável `market.realtime.events`, DLX e DLQ |
| Redis | Serviço presente no Compose; não há evidência suficiente de papel crítico no fluxo de matching |
| Prometheus/Grafana | Coleta e visualização de métricas; seis alvos no teste experimental |

## Comunicação

HTTP/REST JSON é o caminho para autenticação, ordens e consultas; JWT bearer identifica o investidor. AMQP desacopla publicação e consumo. O Market declara a exchange e a fila; `rabbitmq-setup` configura política de dead-letter. A interface commitada usa polling de 2 s. A experimental usa STOMP sobre WebSocket/SockJS para invalidação de consultas, com polling de contingência e atualização REST. A atualização da tela não é a fonte de verdade financeira.

Tópicos públicos: `/topic/market`, `/topic/orderbook/{assetId}`, `/topic/trades/{assetId}`. Destinos privados experimentais: `/user/queue/orders`, `/user/queue/portfolio`. O consumidor envia avisos mínimos, não o ledger completo. REST recupera o estado mais recente. Presença experimental conta usuários distintos por instância, não é contagem distribuída entre réplicas.

## Consistência e concorrência

O núcleo financeiro usa transação única no PostgreSQL para reserva, matching, trades, atualização de saldo/posições e outbox. Isso evita uma transação distribuída entre bancos separados nesta arquitetura. Bloqueios por ativo e contas em ordem determinística evitam gasto duplo e reduzem deadlocks. O mecanismo prioriza melhor preço, depois tempo; o trade usa preço da ordem passiva. Venda sem posição e compra sem saldo são rejeitadas. A chave de idempotência opcional evita duplicação da mesma intenção de ordem por investidor; uso com conteúdo diferente gera conflito. Retentativas limitadas tratam deadlock e falhas de serialização.

Consistência forte é buscada no limite da transação do banco para os invariantes financeiros. Livro, carteira e histórico consultados em chamadas REST diferentes podem refletir instantes distintos. Eventos e visualização são eventualmente consistentes. A entrega do publisher é pelo menos uma vez (at-least-once), não exatamente uma vez. A deduplicação experimental usa cache em memória limitado, não sobrevive a restart e não garante entrega a cada navegador.

## Persistência e falhas

PostgreSQL centraliza dados de usuários, saldo, posição, ativo, ordens, trades e outbox. Migrations versionadas (V3 a V6 no núcleo avançado) evoluem o esquema. Volumes preservam dados ao reiniciar contêineres. Banco único foi escolhido para atomicidade e simplicidade; não há evidência de replicação, failover ou banco distribuído. Redis disponível não altera a garantia financeira.

O Market persiste eventos na outbox dentro da transação; publisher usa confirmação/retorno do broker e retenta com atraso limitado. Se RabbitMQ estiver indisponível, a negociação pode persistir e publicar mais tarde. DLQ isola eventos rejeitados. Versão experimental valida envelope, limita retentativas e registra métricas. Um consumidor desligado pode acumular mensagens na fila durável; recuperação depende da fila existir. No teste AWS, 12 mensagens pendentes foram processadas sem novas rejeições após a troca de versão. As 927 rejeições históricas permaneceram na DLQ, sem replay.

## Segurança e escala

JWT, validação de propriedade e regras de saldo/ativos no backend. Na versão experimental, STOMP CONNECT exige token; destinos são permitidos por lista; eventos privados são direcionados ao principal; expiração é verificada também na saída de mensagens. Sessão expirada não é necessariamente encerrada fisicamente, e a segurança não foi auditada exaustivamente. O teste integrado demonstrou ausência de token recusada, fila direta bloqueada e evento privado isolado nos casos exercitados. Não confundir esse resultado com certificação de segurança.

A arquitetura é modular, porém single-host, com broker simples e uma fila compartilhada para um Realtime. Várias réplicas exigiriam distribuição de eventos por instância, registro de presença compartilhado e validação de capacidade/consistência. O PostgreSQL e o broker são pontos únicos de falha no ambiente atual. Não afirmar cluster multi-host, alta disponibilidade, sharding ou escalabilidade horizontal comprovada.

## Referências do repositório

No commit base: `docker-compose.yml`, `docs/events/market-outbox.md`, `docs/events/realtime-consumer.md`, `docs/adr/0002-transacao-unica-nucleo-negociacao.md` (proposta), `docs/agents.md`, `docs/relatorio-carga-falhas.md`, `docs/api/market-part2.md`, `backend/market-service/.../config/MarketMessagingConfig.java`. A versão experimental não foi publicada; as evidências são os logs de 30/11/2026 e a inspeção local registrada na conversa.
