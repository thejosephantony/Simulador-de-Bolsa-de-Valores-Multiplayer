# Referência de implementação — Realtime

Branch experimental com código produzido com assistência de IA, separado da integração da equipe. Não é entrega acadêmica nem substitui a revisão de autoria exigida pelo enunciado.

## Escopo deste commit

- Autenticação STOMP usando o mesmo decodificador JWT do serviço HTTP; principal pelo UUID em sub.
- Lista explícita de inscrições, bloqueio de SEND e filtro de notificações para sessões expiradas.
- Deduplicação depois do processamento, retry local limitado e validação do envelope.
- Dependências de inicialização do consumidor e coleta Prometheus.

## Limitações e validação

Foi acrescentado um cliente WebSocket nativo com o subconjunto STOMP 1.2 necessário para notificações, reconexão e atualização REST. Não implementa todos os recursos de STOMP, nem heartbeat negociado; falhas silenciosas de rede podem demorar a ser detectadas. A presença é calculada localmente por UUID distinto das sessões autenticadas e consultada por REST; expira junto ao JWT. Ainda faltam comprovação dos testes de ponta a ponta e auditoria de dependências. Consulte também o diagrama em ../diagrams/arquitetura-referencia.md. O cache de deduplicação é local e limitado. Uma falha entre notificações pode resultar em duplicatas parciais; o cliente deve tratar notificações como invalidações e consultar REST. O filtro de expiração impede novas notificações, mas não fecha fisicamente a conexão por si só. Não utilizar em produção ou entregar sem revisão e autorização acadêmica.

A CI original não inicia Realtime e frontend. A aprovação de compilação não comprova autorização, entrega ou recuperação de sessões.

## Testes experimentais

O workflow passa a compilar o frontend e inicia os serviços restantes depois do smoke da outbox, para evitar interferir no teste da fila. O script `tests/integration/realtime-smoke.py` verifica CONNECT, destino proibido, SEND, presença e entrega pública/privada. Resultados devem ser consultados no Actions; nenhum teste de execução foi declarado aprovado antecipadamente. Ainda não cobre recuperação de processo, falha silenciosa de rede ou a renderização no navegador.
