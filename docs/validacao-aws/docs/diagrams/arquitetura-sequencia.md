# Diagramas para revisão da arquitetura

Representações conceituais assistidas por IA; o grupo deve revisar/redesenhar conforme as regras da disciplina. A seta tracejada identifica o canal cuja integração foi testada apenas na versão experimental.

## Componentes

```mermaid
flowchart LR
    U[Investidores] --> F[Home Broker no navegador]
    F -->|HTTP via SSH| VITE
    F -->|REST login| A
    F -->|REST ordens e mercado| M
    F -->|REST carteira| P
    subgraph EC2[EC2 única / Docker Compose]
      VITE[Vite 5173]
      A[Auth 8081]
      M[Market 8082]
      P[Portfolio 8083]
      G[Agent 8084] --> A
      G --> M
      G --> P
      M -->|ledger-core e outbox| DB[(PostgreSQL)]
      P -->|ledger-core e consultas| DB
      A --> DB
      M -->|publisher AMQP| Q[RabbitMQ / fila durável]
      S[Setup DLQ] --> Q
      Q --> R[Realtime 8085]
      Q --> D[DLQ]
      PR[Prometheus] -->|scrape| A
      PR --> M
      PR --> P
      PR --> G
      PR -.-> R
      PR --> Q
      GF[Grafana] --> PR
      RED[(Redis disponível)]
    end
    R -.->|STOMP experimental| F
```

O browser roda no computador do investidor; o servidor de desenvolvimento Vite roda na EC2. As setas REST representam chamadas executadas no navegador. O diagrama não implica dependência funcional do Redis. Prometheus consulta os alvos, não recebe dados de negócio.

## Sequência de negociação

```mermaid
sequenceDiagram
    participant C as Comprador
    participant M as Market
    participant DB as PostgreSQL / ledger-core
    participant Q as RabbitMQ
    participant R as Realtime
    participant V as Vendedor
    C->>M: POST ordem + JWT
    M->>DB: Transação: validação e bloqueios
    M->>DB: Matching, reservas, trade, saldos e outbox
    DB-->>M: Commit atômico
    M-->>C: Resultado REST
    M->>DB: Lê evento pendente
    M->>Q: Publica evento persistente
    Q-->>M: Confirmação
    M->>DB: Marca outbox publicada
    Q->>R: Entrega AMQP
    R-->>C: Enfileira aviso STOMP (experimental)
    R-->>V: Enfileira aviso STOMP (experimental)
    R-->>Q: ACK após processamento (não confirma recepção pelo navegador)
    C->>M: Consulta estado atual
    V->>M: Consulta estado atual
    Note over C,V: Carteira consultada via Portfolio; polling permanece como contingência.
```

## Recuperação do consumidor

```mermaid
flowchart TD
    A[Market confirma transação] --> B[Outbox e publicação]
    B --> C[Fila durável RabbitMQ]
    C --> D{Realtime disponível?}
    D -->|Não| E[Mensagens acumulam na fila]
    E --> F[Recuperar serviço]
    F --> D
    D -->|Sim| G[Consumir e validar]
    G --> H{Evento válido?}
    H -->|Sim| I[Notificar e ACK]
    H -->|Não| J[Rejeição / DLQ]
    I --> K[Cliente consulta estado REST]
```

O fluxo de recuperação foi testado parcialmente na AWS. O tempo de retorno saudável do serviço foi 15,9 s; reconexão automática de navegador não comprovada. A topologia da fila deve existir antes da inicialização do consumidor. A DLQ histórica não foi reprocessada.
