# Referência de implementação — Realtime

Branch experimental com código produzido com assistência de IA, separado da integração da equipe. Não é entrega acadêmica nem substitui a revisão de autoria exigida pelo enunciado.

## Escopo deste commit

- Autenticação STOMP usando o mesmo decodificador JWT do serviço HTTP; principal pelo UUID em sub.
- Lista explícita de inscrições, bloqueio de SEND e filtro de notificações para sessões expiradas.
- Deduplicação depois do processamento, retry local limitado e validação do envelope.
- Dependências de inicialização do consumidor e coleta Prometheus.

## Limitações e validação

Ainda faltam testes de integração de ponta a ponta, presença, cliente STOMP no frontend, reconexão e auditoria de dependências. O cache de deduplicação é local e limitado. Uma falha entre notificações pode resultar em duplicatas parciais; o cliente deve tratar notificações como invalidações e consultar REST. O filtro de expiração impede novas notificações, mas não fecha fisicamente a conexão por si só. Não utilizar em produção ou entregar sem revisão e autorização acadêmica.

A CI original não inicia Realtime e frontend. A aprovação de compilação não comprova autorização, entrega ou recuperação de sessões.
