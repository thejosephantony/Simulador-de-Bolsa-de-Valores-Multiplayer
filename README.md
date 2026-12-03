# Simulador de Bolsa de Valores Multiplayer

**Universidade Federal de Sergipe (UFS) · Sistemas Distribuídos — COMP0470**

Mercado financeiro virtual em que investidores humanos e automatizados negociam ativos simultaneamente. O projeto utiliza o domínio financeiro para estudar concorrência, consistência transacional, comunicação distribuída, recuperação de falhas e observabilidade.

[![CI](https://github.com/thejosephantony/Simulador-de-Bolsa-de-Valores-Multiplayer/actions/workflows/backend-ci.yml/badge.svg?branch=main)](https://github.com/thejosephantony/Simulador-de-Bolsa-de-Valores-Multiplayer/actions/workflows/backend-ci.yml) ![Java 21](https://img.shields.io/badge/Java-21-354b61) ![React](https://img.shields.io/badge/React-18-354b61) ![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-354b61) ![Docker](https://img.shields.io/badge/Docker-Compose-354b61)

[Execução](#execução) · [Arquitetura](#arquitetura) · [Consistência e comunicação](#consistência-e-comunicação) · [Resultados](#resultados) · [Documentação](#documentação)

![Home Broker: negociação e carteira do investidor](docs/validacao-aws/docs/evidencias/05-comprador.jpeg)

*Home Broker durante a validação de negociação na AWS, em 30/11/2026. Captura da versão anterior à atualização WebSocket.*

## Visão geral

A primeira entrega (21/10/2026) apresentou autenticação, catálogo, ordens, livro de ofertas e persistência, com atualização por polling HTTP. A segunda entrega (30/11/2026) incorporou o núcleo de negociação e os mecanismos distribuídos. A integração foi concluída no [PR #11](https://github.com/thejosephantony/Simulador-de-Bolsa-de-Valores-Multiplayer/pull/11), com CI aprovada após o merge na `main`.

- Home Broker com cinco ativos fictícios, preços, volume acumulado, melhores ofertas, carteira, ordens e histórico de trades.
- Ordens limitadas de compra e venda, execução parcial ou total, cancelamento, reserva e liquidação.
- Autenticação JWT, autorização das operações e isolamento das notificações privadas.
- Atualização por WebSocket/STOMP, presença de investidores, reconexão e contingência por polling.
- Dois investidores automatizados: Market Maker e Momentum, operando pelas mesmas APIs dos usuários.
- Transactional Outbox, RabbitMQ, DLQ, métricas e testes automatizados.

## Execução

### Pré-requisitos

Git, Docker Engine ou Docker Desktop com Docker Compose v2 compatível e navegador. Não é necessário instalar Java, Maven ou Node.js no host para a execução em contêineres. A implantação foi validada em uma EC2 com 2 vCPUs e aproximadamente 7,6 GiB de RAM disponíveis; o consumo varia conforme o ambiente.

### 1. Obter o projeto

```bash
git clone https://github.com/thejosephantony/Simulador-de-Bolsa-de-Valores-Multiplayer.git
cd Simulador-de-Bolsa-de-Valores-Multiplayer
git switch main
```

### 2. Configurar o ambiente

Copie `.env.example` para `.env` (`cp .env.example .env` no Linux/macOS ou `Copy-Item .env.example .env` no PowerShell). Revise as variáveis antes da primeira inicialização. Use credenciais próprias para PostgreSQL, RabbitMQ e Grafana, um JWT secret de pelo menos 32 bytes e um token administrativo exclusivo para os agentes. Não versione `.env`.

Para demonstrações controladas, `AGENTS_START_PAUSED=true` inicia os agentes pausados. As contas semeadas possuem senhas públicas e destinam-se exclusivamente a um ambiente acadêmico privado.

### 3. Construir e iniciar

```bash
docker compose config --quiet
docker compose --parallel 1 build
docker compose up -d --no-build
docker compose ps -a
```

A primeira construção pode levar alguns minutos. Os serviços Java devem atingir `healthy`. O contêiner `rabbitmq-setup` configura a DLQ e termina com código 0; esse encerramento é esperado.

### 4. Acessar o sistema

| Componente | Endereço local | Função |
|---|---|---|
| Home Broker | http://localhost:5173 | Interface de negociação |
| Auth | http://localhost:8081/actuator/health | Identidade e JWT |
| Market | http://localhost:8082/actuator/health | Ordens, livro e trades |
| Portfolio | http://localhost:8083/actuator/health | Saldos e posições |
| Agent | http://localhost:8084/actuator/health | Investidores automatizados |
| Realtime | http://localhost:8085/actuator/health | Eventos e presença |
| Grafana | http://localhost:3000 | Painel de observabilidade |
| Prometheus | http://localhost:9090/targets | Alvos de coleta |
| RabbitMQ | http://localhost:15672 | Administração do broker |

PostgreSQL (5432), Redis (6379 por padrão) e AMQP (5672) também integram o Compose. Para acesso remoto, utilize túnel SSH em vez de expor as portas publicamente. O [guia da AWS](docs/validacao-aws/docs/guia-execucao.md) contém o exemplo de encaminhamento de portas e o registro histórico da implantação.

### 5. Demonstração multiplayer

Abra o Home Broker em duas sessões independentes (por exemplo, navegador normal e janela anônima). Utilize `demo_investidor1` e `demo_investidor2`, cujas credenciais e posições iniciais estão em [dados de demonstração](docs/seeds.md). Cada conta semeada de investidor começa com R$ 100.000,00 e 200 ações de cada ativo; novas contas cadastradas começam sem ações.

Com os agentes pausados e observando as ofertas existentes, envie ordens compatíveis de compra e venda para um mesmo ativo. Confira a execução, as quantidades restantes, a carteira e o livro em ambas as sessões. A ordem de execução depende das ofertas já abertas e da prioridade preço-tempo.

### 6. Encerrar

```bash
docker compose stop
```

Os volumes persistentes são preservados. `docker compose down -v` é destrutivo: utilize apenas em um ambiente descartável quando desejar apagar todos os dados.

## Arquitetura

Serviços independentes em Java 21/Spring Boot, interface React/TypeScript e mensageria AMQP. O núcleo financeiro utiliza um PostgreSQL compartilhado com schemas lógicos; não há API Gateway obrigatório nem serviço de machine learning em execução.

```mermaid
flowchart TD
    UI[Home Broker - React e TypeScript]
    AUTH[Auth - 8081]
    MARKET[Market - 8082 / Matching Engine e ledger-core]
    PORT[Portfolio - 8083]
    AGENT[Agent - 8084]
    RT[Realtime - 8085]
    DB[(PostgreSQL - schemas auth, market, portfolio)]
    MQ[(RabbitMQ - exchange market.events)]
    DLQ[(Dead Letter Queue)]
    PROM[Prometheus]
    GRAF[Grafana]
    UI -->|REST| AUTH
    UI -->|REST| MARKET
    UI -->|REST| PORT
    UI <-->|STOMP sobre SockJS / WebSocket| RT
    AGENT -->|REST| AUTH
    AGENT -->|REST| MARKET
    AGENT -->|REST| PORT
    AUTH --> DB
    MARKET -->|Transacao financeira e outbox| DB
    PORT --> DB
    MARKET -->|Publicacao apos commit| MQ
    MQ --> RT
    MQ -->|Rejeicao sem requeue| DLQ
    PROM -.->|Coleta| AUTH
    PROM -.-> MARKET
    PROM -.-> PORT
    PROM -.-> AGENT
    PROM -.-> RT
    PROM -.-> MQ
    GRAF --> PROM
```

| Camada | Tecnologias utilizadas |
|---|---|
| Interface | React 18, TypeScript 5.6, Vite 7, STOMP.js, SockJS |
| Backend | Java 21, Spring Boot 4.1.1, Spring Security, Spring AMQP, Spring WebSocket, Maven |
| Dados | PostgreSQL 16, Flyway; Redis 7 disponível na infraestrutura, fora do núcleo financeiro |
| Mensageria | RabbitMQ 3, AMQP, Transactional Outbox e DLQ |
| Operação | Docker Compose, AWS EC2, Micrometer, Actuator, Prometheus, Grafana |
| Testes | JUnit, Testcontainers, scripts Bash/Python, k6, GitHub Actions |

## Consistência e comunicação

### Matching Engine e liquidação

Ordens de compra são priorizadas por maior preço e ordens de venda por menor preço; empates seguem a sequência de chegada. Ordens cruzadas executam ao preço da oferta passiva, admitindo preenchimento parcial e múltiplos matches. Autonegociação, saldo insuficiente e venda sem posição são rejeitados.

O `ledger-core` integra reservas, liquidação e liberação de recursos à mesma transação PostgreSQL do Market, incluindo ordens, trades e outbox. Bloqueios por ativo e contas em ordem determinística protegem contra consumo concorrente de saldo e posição. A API aceita `Idempotency-Key` opcional, isolada por usuário, para repetir uma intenção sem gerar uma segunda ordem; payload divergente retorna 409. A garantia depende do envio e reuso da chave pelo cliente.

Consulte [contrato financeiro](docs/api/financeiro.md), [contrato do Market](docs/api/market-part2.md) e [ADR do núcleo transacional](docs/adr/0002-transacao-unica-nucleo-negociacao.md).

### Mensageria e sincronização

Eventos confirmados na transação são publicados pelo Market após o commit na exchange durável `market.events`, com confirmação do broker e retentativas. O Realtime consome `market.realtime.events`, valida o envelope, confirma mensagens após processamento, deduplica por identificador em cache local limitado e aplica retry limitado. Mensagens inválidas ou falhas esgotadas são encaminhadas à DLQ.

| Evento | Escopo |
|---|---|
| `book.changed` | Público |
| `trade.executed` | Público |
| `order.changed` | Privado |
| `portfolio.changed` | Privado |

Canais STOMP: `/topic/market`, `/topic/orderbook/{assetId}`, `/topic/trades/{assetId}`, `/user/queue/orders` e `/user/queue/portfolio`. O CONNECT exige JWT; inscrições são autorizadas por destino e as filas privadas são vinculadas à identidade autenticada. O cliente usa notificações como invalidações, reconsultando REST em vez de manter uma cópia financeira autoritativa a partir de eventos. A presença é consultada em `/api/v1/presence`.

O modelo de entrega é **pelo menos uma vez** (*at-least-once*), não exatamente uma vez. A deduplicação em memória é limitada e não sobrevive ao reinício. A recuperação do snapshot REST permite convergência mesmo após perda ou duplicação de notificações.

Referências: [contrato da outbox](docs/events/market-outbox.md) e [topologia e diretrizes do consumidor](docs/events/realtime-consumer.md). As diretrizes históricas deste último arquivo não substituem a implementação atual.

## Testes e observabilidade

A CI compila backend e frontend, verifica dependências, valida o Compose e executa testes de negociação, concorrência/rollback, outbox e integração STOMP. A execução [pós-merge de 30/11/2026](https://github.com/thejosephantony/Simulador-de-Bolsa-de-Valores-Multiplayer/actions/runs/46468664131) foi concluída com sucesso no commit `da53ee5`.

Para desenvolvimento local (Java 21/Maven e Node 22, além de Docker para testes integrados):

```bash
mvn -B -ntp -f backend/pom.xml clean verify
cd frontend
npm ci
npm run build
npm audit --audit-level=high
```

Os scripts de integração estão em [`scripts/`](scripts/), e os testes de carga e falhas em [`tests/`](tests/). Utilize uma instalação isolada para os testes que criam contas, alteram dados ou interrompem serviços. O teste de outbox requer o consumidor Realtime desativado; reproduza a sequência do [workflow](.github/workflows/backend-ci.yml) em vez de executar todos os scripts sobre a demonstração.

Prometheus coleta métricas dos cinco serviços Java e do RabbitMQ. Grafana disponibiliza o painel provisionado. Para inspeção do Realtime, consulte `/actuator/prometheus` na porta 8085 e a métrica `realtime_events_total`, com resultados `processed`, `duplicate`, `invalid`, `retry` e `dead_letter`.

## Resultados

### Negociação funcional — AWS, 30/11/2026

Uma compra de 100 ações BANK4 a R$ 17,82 executou inicialmente 2 ações; uma venda posterior de outro investidor executou mais 10. Permaneceram 88 ações da ordem de compra no livro. O comprador apresentou R$ 99.786,16 em conta, R$ 1.568,16 reservados e R$ 98.218,00 disponíveis; suas 12 ações valiam R$ 213,84, totalizando patrimônio de R$ 100.000,00 no instante observado.

| Comprador | Vendedor |
|---|---|
| ![Carteira do comprador](docs/validacao-aws/docs/evidencias/05-comprador.jpeg) | ![Venda executada](docs/validacao-aws/docs/evidencias/06-vendedor.jpeg) |

### Desempenho — ambiente local, 26/11/2026

Teste k6 de 45 segundos por nível, em Docker Desktop, com cinco ativos e agentes pausados. Resultados da rodada corrigida do teste, anteriores à integração final do Realtime:

| Usuários virtuais | Requisições/s | Ordens/s | Latência p95 da ordem | Erros HTTP |
|---:|---:|---:|---:|---:|
| 5 | 38,4 | 9,5 | 23 ms | 0% |
| 20 | 150,3 | 37,3 | 34 ms | 0% |
| 50 | 361,9 | 90,2 | 58 ms | 0% |
| 100 | 697,1 | 173,8 | 63 ms | 0% |

O pool de conexões do Market atingiu 10/10 no nível de 100 usuários. Os resultados indicam crescimento da vazão sob a carga oferecida, não capacidade máxima ou garantia de desempenho em produção. Não são medições realizadas na AWS. Consulte o [relatório de carga e falhas](docs/relatorio-carga-falhas.md) e os [resultados brutos](tests/performance/results/).

### Resiliência e validação da integração — AWS, 30/11/2026

| Evidência registrada | Resultado |
|---|---|
| Contêineres permanentes em execução | 11 de 11 |
| Serviços Java com health UP | 5 de 5 |
| Alvos Prometheus UP | 6 de 6 |
| Cenários do smoke test Realtime | 10 de 10 aprovados |
| Recuperação do contêiner Realtime | 15,9 s |
| Eventos pendentes processados após correção | 12 de 12, sem aumento da DLQ nessa medição |

A implantação inicial revelou problemas na ordem de inicialização da fila e na conversão do timestamp `Instant`. As correções foram testadas primeiro em uma atualização experimental da EC2 e posteriormente integradas à `main` pelo PR #11. Os testes locais anteriores registraram ainda recuperação do RabbitMQ, Portfolio, Market e agentes.

### Limitações

- Implantação em host único; não foram demonstradas alta disponibilidade multi-host, replicação do banco ou escalabilidade horizontal do Realtime.
- As capturas da negociação são anteriores à atualização WebSocket; a integração STOMP foi validada por clientes automatizados. O reinício do contêiner não prova, isoladamente, reconexão automática do navegador.
- A CI utiliza infraestrutura nova para os testes do backend e Realtime, mas não substitui um teste manual de inicialização integral de todos os contêineres e da interface.
- Mensageria não garante ordenação global nem entrega exatamente uma vez; a outbox e a reconciliação REST protegem o estado autoritativo.
- Ambiente acadêmico, não uma plataforma financeira real. O Compose utiliza portas publicadas e configuração de demonstração; não deve ser exposto à internet sem revisão de segurança, TLS e controle de acesso.

## Documentação

| Documento | Conteúdo |
|---|---|
| [Dossiê AWS](docs/validacao-aws/LEIA-ME.md) | Evidências e validação histórica de 30/11 |
| [Relatório de validação](docs/validacao-aws/docs/relatorio-validacao.md) | Negociação, falhas, métricas e requisitos R1–R15 |
| [Diagramas](docs/validacao-aws/docs/diagrams/arquitetura-sequencia.md) | Arquitetura, negociação e recuperação |
| [Guia de execução](docs/validacao-aws/docs/guia-execucao.md) | Operação local e túnel SSH |
| [Roteiro de demonstração](docs/validacao-aws/docs/roteiro-demonstracao.md) | Apresentação e falha controlada |
| [Agentes](docs/agents.md) | Estratégias, limites e controle administrativo |
| [Seeds](docs/seeds.md) | Contas e emissão inicial |
| [Infraestrutura](infra/README.md) | Broker, métricas e dashboards |
| [Testes](tests/README.md) | Procedimentos de carga e falhas |
| [Decisões arquiteturais](docs/adr/README.md) | Registro de decisões técnicas |

Os documentos do dossiê descrevem o estado observado durante os testes, inclusive pendências anteriores ao merge. O status atual da integração está registrado neste README e no PR #11. A documentação preserva a separação entre evidências históricas e a versão publicada.

## Organização do repositório

```text
backend/
  auth-service/       # Cadastro, autenticação e JWT
  market-service/     # Matching, ordens, trades e outbox
  portfolio-service/  # Consulta de carteira e saldos
  ledger-core/        # Regras e transações financeiras
  realtime-service/   # Mensageria, WebSocket e presença
  agent-service/      # Investidores automatizados
frontend/            # Home Broker
infra/               # RabbitMQ, banco e observabilidade
scripts/             # Testes de integração
tests/               # Testes de carga e falhas
docs/                # Contratos, ADRs e evidências
docker-compose.yml
```

Os diretórios `backend/gateway` e `backend/ai-service` pertencem ao planejamento inicial e não compõem a implantação atual.

## Equipe e contexto acadêmico

**Integrantes:** Thayla Almeida Figueiredo, Joseph Antony dos Santos Leite e Jeferson Gonzaga dos Santos Filho.

**Professor:** Rafael Oliveira Vasconcelos. **Disciplina:** Sistemas Distribuídos (COMP0470), UFS, 2026.

A assistência de IA está registrada na documentação e no [histórico do PR #11](https://github.com/thejosephantony/Simulador-de-Bolsa-de-Valores-Multiplayer/pull/11#issuecomment-7285586052), com autorização informada pelo integrante.

Projeto acadêmico. Não envolve dinheiro real e não constitui recomendação de investimento. Não há licença de software formalmente definida neste README.
