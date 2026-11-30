# Dossiê de revisão final — Simulador de Bolsa de Valores Multiplayer

**UFS · Sistemas Distribuídos (COMP0470) · 30/11/2026**  
Equipe indicada no plano de 26/11: Joseph, Thayla e Jeferson.  
Repositório: https://github.com/thejosephantony/Simulador-de-Bolsa-de-Valores-Multiplayer

**Natureza deste material:** compilação assistida por IA para revisão do grupo, baseada em capturas, logs fornecidos e arquivos do repositório. Não constitui declaração de autoria humana nem autorização para entregar código produzido por IA. A especificação da disciplina proíbe códigos de outros humanos ou não-humanos; o grupo deve observar essa regra, consultar o professor sobre o uso de assistência e redigir/validar sua documentação conforme permitido.

## Conteúdo

| Arquivo | Finalidade |
|---|---|
| [Guia de execução](docs/guia-execucao.md) | Instalação, serviços, SSH e operação |
| [Arquitetura e decisões](docs/arquitetura.md) | Comunicação, banco, consistência, segurança e falhas |
| [Diagramas](docs/diagrams/arquitetura-sequencia.md) | Componentes, transação e recuperação |
| [Relatório de validação](docs/relatorio-validacao.md) | Resultados AWS, carga anterior, requisitos e evidências |
| [Roteiro de demonstração](docs/roteiro-demonstracao.md) | Apresentação e falha controlada |
| [Checklist de fechamento](docs/checklist-entrega.md) | Revisão de autoria, integração e pendências |
| [Evidências](docs/evidencias/README.md) | Seis capturas e extratos dos logs |

## Situação na data da revisão

- Base da implantação inicial: `3a270c93e8263c034044b7cbeb289710b78d55e0`, branch `feature/part2-final-integration`.
- Main observada: `62d5615d2111a5a94b9fe574fc3e2199271adfcd`. PR #11 aberto, rascunho e mergeable na consulta de 30/11.
- A implantação experimental foi produzida a partir do índice Git local (23 arquivos alterados), sem commit ou push; reutilizou o banco e os volumes originais.
- Os testes de negociação no navegador são da versão commitada. Os testes de STOMP, presença, DLQ e métricas do Realtime são da versão experimental. Não misturar esses resultados.
- Na versão experimental: 11 contêineres permanentes ativos, 5 serviços Java UP, 6 alvos Prometheus UP, 10 verificações do smoke test aprovadas; recuperação do contêiner Realtime em 15,9 s. A reconexão no navegador, a inicialização limpa e a CI das 23 mudanças não foram comprovadas.

Nenhum arquivo do repositório foi sobrescrito. Este dossiê deve ser mantido separado até a revisão do grupo. As credenciais e a chave SSH não estão incluídas.
