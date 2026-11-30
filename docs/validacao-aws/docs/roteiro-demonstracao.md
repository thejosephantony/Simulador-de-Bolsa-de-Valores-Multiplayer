# Roteiro sugerido de apresentação — 6 a 8 minutos

Material de estudo e organização; apresentar somente código e recursos permitidos pelo professor. Não afirmar que os resultados experimentais correspondem ao commit público. Tempo sugerido, não requisito da disciplina.

| Tempo | Tópico | O que mostrar |
|---|---|---|
| 0:00–0:45 | Contexto | Mercado fictício, cinco ativos, dois investidores e agentes automatizados |
| 0:45–1:45 | Arquitetura | REST, PostgreSQL/ledger-core, outbox, RabbitMQ, Realtime e Docker Compose |
| 1:45–3:15 | Negociação | Duas sessões, ordens compatíveis, execução parcial/total, saldo e carteira |
| 3:15–4:45 | Falha controlada | Interrupção do Realtime, impacto, preservação da transação e recuperação; alternativa RabbitMQ |
| 4:45–5:45 | Monitoramento | Health checks, Prometheus, métricas e resultados de carga anteriores |
| 5:45–6:30 | Limites | Single-host, banco único, consistência eventual da interface, entregas at-least-once, pendências |

## Antes de apresentar

Confirme qual versão está autorizada, que o professor consegue acessar o GitHub, que o túnel SSH funciona e que há duas contas com saldo e posições. Pausar agentes para negociação determinística; verifique o livro atual, pois os preços e quantidades podem ter mudado. Não reutilizar automaticamente os valores históricos de BANK4. Deixar logs e capturas disponíveis como evidência complementar.

## Falha obrigatória (seção 15)

Escolha um componente que possa falhar sem comprometer os dados. Se a versão permitida possuir consumidor funcional, o roteiro é:

1. Mostrar a tela e os serviços saudáveis; registrar as filas, saldo e ordem antes da falha.
2. Parar somente Realtime com `docker compose -p simulador-bolsa stop realtime-service` (na EC2; use sudo).
3. Explicar que a entrega de avisos fica indisponível. O Market e o banco permanecem disponíveis. Demonstrar nova ordem de teste somente se autorizado; comparar estado REST e fila.
4. Recuperar com `docker compose -p simulador-bolsa up -d --no-deps --no-build --wait --wait-timeout 120 realtime-service`.
5. Mostrar health UP, consumo da fila e estado final da carteira. Observar reconexão sem atualizar manualmente; se não ocorrer, registrar como falha, não como aprovação.

Alternativa para o núcleo original: demonstrar indisponibilidade do RabbitMQ e recuperação da outbox, conforme o roteiro e script originais `tests/failure/failure-scenarios.sh` e `scripts/outbox-smoke-test.sh`. Atenção: o script outbox foi desenhado para verificar acúmulo na fila sem consumidor; não executá-lo indiscriminadamente com Realtime ativo. Usar ambiente dedicado e seguir documentação do grupo. Não purgar DLQ ou remover volumes.

## Perguntas técnicas para estudar

- Por que o ledger e matching usam a mesma transação? Para preservar reservas, saldos, posições e trades atomicamente.
- Por que AMQP e outbox? Separar a negociação síncrona da entrega eventual de eventos; persistir intenção de publicação mesmo com broker indisponível.
- Qual o limite de at-least-once? Pode haver duplicatas; ACK do broker não prova recepção no navegador.
- Por que não dizer que a AWS é um cluster? Todos os serviços rodam em uma EC2, sem replicação multi-host demonstrada.
- Qual o gargalo observado no teste de 100 VUs? Pool do Market saturado e cauda de latência maior, em ambiente local anterior.
- O que os incidentes ensinaram? Health de broker não garante existência da fila; health HTTP não garante desserialização nem processamento de eventos.
