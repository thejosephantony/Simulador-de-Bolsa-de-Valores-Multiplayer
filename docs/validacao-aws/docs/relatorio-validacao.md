# Relatório técnico de validação — 30/11/2026

Material de revisão assistida por IA. As evidências abaixo foram fornecidas pelo operador; não representam nova execução realizada por quem compilou o relatório.

## 1. Ambiente e rastreabilidade

| Item | Valor observado |
|---|---|
| Ambiente AWS | EC2 única, Ubuntu 24.04 LTS amd64, região us-east-1 |
| Recursos finais | 2 vCPUs, 7,6 GiB RAM, 38 GiB de disco, sem swap |
| Docker | Engine 29.10.1; Compose 5.8.1 |
| Versão inicial | `3a270c9`, branch `feature/part2-final-integration` |
| Versão experimental | Índice Git local: 23 arquivos, +2.843/-403 linhas; sem commit |
| Forma de acesso | Túnel SSH, frontend e APIs em localhost no Windows |
| Build inicial | 6 imagens construídas; aproximadamente 216,8 s |
| Build experimental | Realtime e Frontend; aproximadamente 51,4 s |

A versão experimental foi instalada em diretório separado usando o mesmo nome de projeto Compose e volumes. Não é um teste em banco novo. A compilação das imagens não executa todos os testes Maven (Dockerfiles usam `-DskipTests`).

## 2. Testes de negociação no navegador (commit inicial)

O comprador iniciou com R$ 100.000,00 e nenhuma ação. BANK4 tinha venda de 2 ações por R$ 17,82. Enviou compra de 100 ao mesmo preço, com execução parcial de 2 e permanência de 98 no livro. Em seguida, outro investidor vendeu 10 ao mesmo preço e a ordem de venda foi totalmente executada. A compra acumulou 12 ações executadas, restando 88.

| Indicador do comprador | Inicial | Após 2 ações | Após mais 10 ações |
|---|---:|---:|---:|
| Saldo em conta | R$ 100.000,00 | R$ 99.964,36 | R$ 99.786,16 |
| Saldo reservado | R$ 0,00 | R$ 1.746,36 | R$ 1.568,16 |
| Saldo disponível | R$ 100.000,00 | R$ 98.218,00 | R$ 98.218,00 |
| Posição BANK4 | 0 | 2 | 12 |
| Valor em ativos | R$ 0,00 | R$ 35,64 | R$ 213,84 |
| Patrimônio | R$ 100.000,00 | R$ 100.000,00 | R$ 100.000,00 |
| Quantidade restante | — | 98 | 88 |
| Volume negociado no mercado | 61 | 63 | 73 |

A venda de 10 ações ocorreu às 13:16:15 (horário exibido no navegador), total de R$ 178,20. O vendedor exibiu saldo de R$ 100.178,20 e nenhum saldo reservado; a captura não inclui todas as posições do vendedor nem seu estado imediatamente anterior. Ambas as interfaces exibiram o mesmo preço, volume, livro e trade. A atualização exibida é polling de 2 segundos, não evidência de WebSocket no navegador. O banner do comprador continuou informando o resultado inicial (2 executadas) embora a tabela mostrasse 12; melhoria de UX pendente. Não houve confirmação visual posterior do cancelamento da ordem de 88 unidades. Agentes foram reativados depois; não assumir que a ordem permaneça aberta.

Capturas: [E01 login](evidencias/01-login.jpeg), [E02 estado inicial](evidencias/02-estado-inicial.jpeg), [E03 livro após matching](evidencias/03-livro-parcial.jpeg), [E04 carteira após matching](evidencias/04-carteira-parcial.jpeg), [E05 comprador](evidencias/05-comprador.jpeg), [E06 vendedor](evidencias/06-vendedor.jpeg).

## 3. Falhas descobertas na AWS

| Incidente | Evidência | Interpretação / ação |
|---|---|---|
| F-AWS-01: fila ausente no startup | `404 NOT_FOUND - no queue 'market.realtime.events'`; exit 1; OOMKilled false | Market declara a fila, Realtime iniciou cedo. Reinício após declaração recuperou startup. Versão experimental altera dependências; deploy limpo ainda não testado. |
| F-AWS-02: erro de conversão JSON | `InvalidDefinitionException: java.time.Instant not supported`; 813 mensagens na DLQ inicialmente, 927 após parar consumidor | Health UP não prova processamento. Versão experimental usa leitura explícita do JSON/validação do envelope. |
| F-AWS-03: recuperação de eventos | 12 pendentes antes da atualização; depois processed=12, invalid=0, retry=0, dead_letter=0; fila 0, consumidor 1, DLQ 927 | Eventos pendentes processados sem novas rejeições nesta janela. DLQ histórica preservada, não reprocessada. |
| F-AWS-04: parada controlada do Realtime | `stop` em 1,1 s; retorno Healthy em 15,9 s | Serviço recuperado. Reconexão automática e ausência de perda perceptível no navegador ainda não evidenciadas. |

## 4. Validação experimental de STOMP e mensageria

O script `scripts/realtime-smoke-test.py`, presente apenas na versão experimental local, terminou `REALTIME SMOKE TEST PASSED`. A biblioteca websocket-client 1.9.2 foi instalada em venv na EC2.

| Cenário | Resultado registrado |
|---|---|
| Dois investidores conectados | OK |
| Múltiplas abas contam uma vez | OK |
| Notificação pública a ambos | OK |
| Mensagem duplicada identificada | OK |
| Evento privado isolado por investidor | OK |
| Inscrição direta em fila bloqueada | OK |
| Conexão sem token bloqueada | OK |
| Mensagem inválida encaminhada à DLQ | OK |
| Métricas coletadas pelo Prometheus | OK |
| Presença atualizada após desconexão | OK |

A injeção deliberada de mensagem inválida gera uma entrada adicional na DLQ. Não foi registrado o tamanho final após todos os testes. Resultado não equivale a validação completa de navegador, auditoria de segurança ou entrega exatamente uma vez. Não confundir o script experimental com CI remota.

## 5. Estado operacional final

11 serviços permanentes em execução; setup RabbitMQ encerrado com código 0. Cinco endpoints Java `/actuator/health` retornaram UP, e seis alvos `up=1` no Prometheus (Auth, Market, Portfolio, Agent, Realtime e RabbitMQ). Grafana e frontend em execução; captura de dashboard não fornecida. Agentes reativados e saudáveis.

| Serviço | CPU pontual | RAM (MiB) |
|---|---:|---:|
| Market | 0,65% | 398,2 |
| Portfolio | 0,37% | 340,7 |
| Auth | 8,52% | 339,8 |
| Realtime | 10,03% | 235,4 |
| Agent | 7,24% | 182,5 |
| RabbitMQ | 107,07% | 139,3 |
| PostgreSQL | 0,48% | 89,29 |
| Frontend | 0,13% | 70,3 |
| Grafana | 0,10% | 54,24 |
| Prometheus | 0,47% | 28,55 |
| Redis | 0,65% | 3,379 |

Soma aproximada de 1.881,7 MiB (1,84 GiB), sem contar toda a memória do host. CPU do Docker pode passar de 100% em máquina multicore. Uma amostra não constitui teste de carga ou pico sustentado.

## 6. Testes de carga anteriores — 26/11/2026

Fonte: `docs/relatorio-carga-falhas.md` e resultados brutos em `tests/performance/results/`, commit base `3a270c9`. Ambiente Windows 11/Docker Desktop, 16 CPUs, 7,6 GB para Docker, k6 0.55 na rede Compose, 45 s por nível, cinco ativos, agentes pausados; vendedores disputavam a mesma conta.

| VUs | Req/s | Ordens/s | Ordens que geraram trade/s | Ordem p50 | Ordem p95 | Ordem p99 | Falha HTTP |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 5 | 38,4 | 9,5 | 4,4 | 10 ms | 23 ms | 30 ms | 0% |
| 20 | 150,3 | 37,3 | 18,3 | 10 ms | 34 ms | 51 ms | 0% |
| 50 | 361,9 | 90,2 | 44,3 | 13 ms | 58 ms | 96 ms | 0% |
| 100 | 697,1 | 173,8 | 85,7 | 12 ms | 63 ms | 110 ms | 0% |

Vazão cresce com carga oferecida; p99 aumenta, com pool Market chegando a 10/10. Pico de CPU Market 6,5% da máquina de 16 CPUs (~1 núcleo); heap máximo 174 MB. O relatório registra primeira rodada de 5 VUs com 97 HTTP 409 (5,7%) por autonegociação, corrigida no preparo do teste; a tabela é da rodada posterior. Ordens que geraram trade não equivalem ao número total de trades; latência da ordem não mede separadamente a execução da negociação. Não houve teste de carga repetido na AWS nem na versão experimental. Resultados não demonstram capacidade de produção, escala horizontal ou desempenho em rede externa.

O relatório anterior também registra falhas controladas de RabbitMQ, Portfolio, Market e Agent, com conservação global de R$ 1.400.000,00 e 29.500 ações naquele ambiente de seeds. Não atribuir esses totais à EC2 atual. Testes de concorrência, rollback e outbox passaram anteriormente conforme relatório e CI da base. No Maven local da versão experimental houve 72 testes contabilizados: 55 executados sem falhas, 17 do ledger ignorados por falta de Docker. Frontend compilou. CI das 23 alterações não foi executada remotamente.

## 7. Rastreabilidade dos requisitos (seção 10 da especificação)

| ID | Requisito | Evidência e ressalva |
|---|---|---|
| R1 | Múltiplos clientes | Duas contas no navegador negociaram; duas conexões STOMP experimentais. |
| R2 | Autenticação | Login no navegador e JWT; teste experimental sem token recusado. |
| R3 | Home Broker | Seis capturas mostram login, ativos, livro, histórico, carteira e ordens. |
| R4 | Ativos | BANK4, ENER3, FOOD3, RETL3, TECH3. |
| R5 | Ordens | Compra e venda na AWS; validações de saldo/posição e idempotência em testes anteriores. |
| R6 | Livro de ofertas | Livro comum; quantidade restante 98 e depois 88. |
| R7 | Matching | Parcial 2/100, venda total de 10; preço passivo e prioridade em testes anteriores. |
| R8 | Sincronização | Polling demonstrado na base; STOMP automatizado na experimental; navegador STOMP pendente. |
| R9 | Persistência | PostgreSQL, testes anteriores de restart; atualização experimental preservou dados; restart do banco na AWS não registrado. |
| R10 | IA/agentes | Estratégias Market Maker/Momentum, trades e testes anteriores; serviço reativado saudável na AWS. |
| R11 | Falhas | Quatro cenários anteriores; Realtime recuperado na AWS; reconexão do navegador pendente. Demonstração ao vivo ainda exigida. |
| R12 | Escalabilidade | 5/20/50/100 VUs anteriores, sem teste AWS; sem cluster multi-host. |
| R13 | Observabilidade | Health, métricas do consumidor e 6 alvos UP experimental; rastreabilidade completa de cada ordem não demonstrada. |
| R14 | Segurança | Validações REST anteriores; autenticação/isolamento STOMP experimental; não é auditoria exaustiva. |
| R15 | Contêineres | Deploy AWS e atualização experimental com 11 permanentes + setup; startup limpo experimental pendente. |

## 8. Conclusão e limites de entrega

O núcleo financeiro e o multiplayer foram demonstrados no commit original. A infraestrutura com a variante experimental ficou operacional e passou nos cenários integrados registrados. Há evidência real de falhas e recuperação, não apenas de compilação. A entrega acadêmica não está fechada: falta confirmar versão autorizada, revisão de autoria e documentação pelo grupo, CI dessa versão, execução limpa, reconexão visual, demonstração obrigatória e acesso do professor ao repositório. Não afirmar 100% de atendimento ou nota prevista.

## 9. Fontes

- `01 Projeto.pdf`, seções 7, 10, 12.5, 14–17 e observação final de autoria; plano interno atualizado de 26/11/2026.
- Repositório e [PR #11](https://github.com/thejosephantony/Simulador-de-Bolsa-de-Valores-Multiplayer/pull/11), consulta em 30/11/2026; [commit base](https://github.com/thejosephantony/Simulador-de-Bolsa-de-Valores-Multiplayer/tree/3a270c93e8263c034044b7cbeb289710b78d55e0).
- [Evidências locais](evidencias/README.md), capturas e extratos de logs do operador de 30/11/2026, incluindo verificação final dos serviços.
