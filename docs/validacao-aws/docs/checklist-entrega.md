# Checklist de fechamento — revisão pelo grupo

## Evidências já obtidas

- [x] Deploy inicial e build das seis imagens na AWS.
- [x] Autenticação e Home Broker; dois investidores e matching parcial/total; liquidação do comprador nos cenários registrados.
- [x] Testes de carga anteriores em 5, 20, 50 e 100 VUs, resultados no repositório.
- [x] Diagnóstico das duas falhas do Realtime no commit original.
- [x] Smoke experimental 10/10, recuperação saudável em 15,9 s, 11 contêineres ativos e 6 alvos UP.
- [x] Dossiê de revisão com capturas e logs selecionados (assistido por IA).

## Bloqueios para submissão

- [ ] Verificar com o professor a regra de autoria. A especificação proíbe códigos de outros humanos ou não-humanos. Não incorporar código experimental produzido por IA como se fosse trabalho autoral dos integrantes. O teste experimental não autoriza sua submissão.
- [ ] Grupo revisar, adaptar/redigir documentação conforme permitido; confirmar decisões e responsabilidades. Não atribuir autoria indevida.
- [ ] Identificar o commit exato permitido para avaliação. As 23 alterações continuam locais; PR #11 aberto em rascunho na última consulta.
- [ ] Confirmar que a versão autorizada compila, inicia de forma limpa em ambiente isolado e passa CI; não apagar volumes do ambiente de evidências.
- [ ] Confirmar atualização STOMP e reconexão de navegador na versão autorizada, com duas contas e sem recarga manual.
- [ ] Verificar README, diagramas, configurações e relatório de testes no repositório da entrega; conferir segredos e arquivos de credenciais excluídos.
- [ ] Grupo revisar PR, autorias e integração, somente após confirmar conformidade acadêmica; compartilhar o repositório com o professor e confirmar acesso.
- [ ] Realizar demonstração de falha na apresentação (obrigatória, seção 15).
- [ ] Encerrar uso da EC2 após a apresentação; parar instância quando não necessária, sem apagar dados inadvertidamente. Verificar custos de armazenamento e IP.

## Comandos de inspeção (PowerShell, sem alterações)

```powershell
Set-Location "$env:USERPROFILE/Downloads/Simulador-de-Bolsa-de-Valores-Multiplayer"
git status --short
git diff --cached --stat
git diff --cached --check
git log -5 --oneline
gh pr view 11
gh pr checks 11
```

A CI verde da base não valida alterações locais não publicadas. Não executar commit, push ou merge do material experimental sem a revisão e autorização necessárias. Este pacote não altera o repositório, nem configura a AWS por conta própria.
