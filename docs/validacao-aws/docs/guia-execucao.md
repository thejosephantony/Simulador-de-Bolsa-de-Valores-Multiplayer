# Guia de execução e operação

## Pré-requisitos

Docker Engine e Docker Compose; Git (ou arquivo exportado do commit); navegador. Para o teste realizado, EC2 Ubuntu 24.04 amd64, 2 vCPUs, 7,6 GiB RAM visível e disco de 38 GiB visíveis ao sistema. Não é necessário instalar Java ou Node no host para construir as imagens. A máquina de 1 GiB inicialmente escolhida foi redimensionada antes do build. Uma EC2 única não equivale a um cluster multi-host.

## Execução em ambiente de teste privado

No diretório raiz do repositório autorizado, com configuração revisada pelo grupo:

```sh
docker compose config --quiet
docker compose --parallel 1 build
docker compose up -d --no-build
docker compose ps -a
```

Use `sudo` no Ubuntu quando necessário. Consulte `.env.example` para a lista de variáveis. Em instalação nova, configure segredos próprios antes de iniciar: JWT (mínimo 32 bytes para HS256), PostgreSQL, RabbitMQ, Grafana e token administrativo de agentes. Não publique `.env`. Alterar credenciais de uma instalação existente com volumes persistentes exige planejamento/migração, não apenas editar o arquivo. O Compose de teste publica portas em todas as interfaces; mantenha o Security Group limitado a SSH a partir do IP do operador, inclusive IPv6, e não exponha banco, Redis, broker ou painéis. O Grafana possui acesso anônimo de visualizador na configuração base: não é configuração de produção.

**Limitação conhecida da base `3a270c9`:** Realtime pode iniciar antes da declaração da fila pelo Market e falhar na conversão de `Instant` mesmo depois de iniciado. Para estudar o núcleo REST, mantenha o Realtime parado até que o grupo implemente e valide a solução permitida. A versão experimental foi testada em atualização de uma instalação existente; não houve prova de deploy limpo dessa versão.

## Acesso e portas

| Porta | Componente | Uso |
|---:|---|---|
| 5173 | Frontend React/Vite | Home Broker |
| 8081 | Auth | Cadastro e login |
| 8082 | Market | Ativos, ordens, livro e trades |
| 8083 | Portfolio | Saldo e carteira |
| 8084 | Agent | Agentes e controle administrativo |
| 8085 | Realtime | STOMP/SockJS, presença experimental |
| 5432 | PostgreSQL | Persistência |
| 6379 | Redis | Infraestrutura disponível; papel na negociação não comprovado |
| 5672 | RabbitMQ | AMQP |
| 15672 | RabbitMQ | Administração |
| 9090 | Prometheus | Métricas |
| 3000 | Grafana | Painéis |

A partir do Windows, use túnel SSH para os serviços de interface e API. Exemplo operacional (não é código-fonte do projeto):

```powershell
$serverIp = Read-Host "IPv4 atual da EC2"
$key = "$env:USERPROFILE/Downloads/simulador-bolsa.pem"
ssh -i $key -N -o ExitOnForwardFailure=yes `
  -L 5173:127.0.0.1:5173 `
  -L 8081:127.0.0.1:8081 `
  -L 8082:127.0.0.1:8082 `
  -L 8083:127.0.0.1:8083 `
  -L 8084:127.0.0.1:8084 `
  -L 8085:127.0.0.1:8085 `
  -L 3000:127.0.0.1:3000 `
  -L 9090:127.0.0.1:9090 `
  -L 15672:127.0.0.1:15672 "ubuntu@$serverIp"
```

Mantenha o túnel aberto. Acesse http://localhost:5173. Use duas sessões independentes do navegador. Contas de demonstração e seeds estão descritos no arquivo original `docs/seeds.md`; não reutilize credenciais reais. Grafana: http://localhost:3000; Prometheus: http://localhost:9090; RabbitMQ: http://localhost:15672. O endereço público pode mudar após parar e iniciar a EC2.

## Operação no host

No ambiente de teste AWS já existente, o nome do projeto é `simulador-bolsa`. Execute a partir do diretório da versão efetivamente implantada (`~/simulador-bolsa-teste` para a experimental).

```sh
sudo docker compose -p simulador-bolsa ps -a
sudo docker compose -p simulador-bolsa logs --tail=50 realtime-service
sudo docker stats --no-stream
curl -fsS http://localhost:8085/actuator/health
curl -fsS 'http://localhost:9090/api/v1/query?query=up'
```

`rabbitmq-setup` terminar com código 0 é esperado. `docker compose stop` preserva volumes. Não execute `down -v` ou purge da DLQ na instalação com dados de demonstração. Após apresentar, pare a EC2 no console se não precisar mantê-la ativa; armazenamento e outros recursos podem continuar gerando custos. Não encerre (terminate) sem avaliar a necessidade dos dados.
