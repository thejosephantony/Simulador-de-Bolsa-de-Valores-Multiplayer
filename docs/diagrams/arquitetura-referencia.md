# Arquitetura da branch de referência

Material experimental elaborado com assistência de IA. O diagrama representa o código nesta branch, não uma validação de execução.

```mermaid
flowchart LR
    U["Investidores / React"] -->|"HTTP REST + JWT"| A["Auth :8081"]
    U -->|"HTTP REST + JWT"| M["Market :8082"]
    U -->|"HTTP REST + JWT"| P["Portfolio :8083"]
    U <-->|"STOMP WebSocket + JWT"| R["Realtime :8085"]
    N["Agentes :8084"] -->|REST| A
    N -->|REST| M
    N -->|REST| P
    A --> DB[("PostgreSQL")]
    M --> L["Matching + ledger-core + outbox"]
    L -->|"Uma transação SQL"| DB
    P --> DB
    L -->|"Após commit; AMQP"| Q["RabbitMQ / fila / DLQ"]
    Q --> R
    A & M & P & N & R -->|Métricas| PM["Prometheus"]
    PM --> G["Grafana"]
```

O ledger é uma biblioteca incorporada ao Market, não um serviço remoto. O PostgreSQL físico é compartilhado; as transações financeiras são locais e atômicas. As notificações são assíncronas e podem repetir ou chegar fora de ordem; o cliente consulta REST após eventos e reconexão. A referência usa uma instância Realtime, cache e sessões em memória. A fila compartilhada não garante broadcast entre réplicas. Redis está no Compose, mas não é apresentado como componente do fluxo financeiro.
