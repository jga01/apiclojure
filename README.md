# Calculadora de Calorias

Projeto de Programação Funcional (T300 - 2026.1, Unifor) - AV3.

Aplicação cliente/servidor escrita **inteiramente em Clojure** que registra
ganho calórico (consumo de alimentos) e perda calórica (atividades físicas),
e consulta extrato e saldo de calorias por período.

## Arquitetura

```
Front-end (CLI)  --HTTP/JSON-->  Back-end (API)  --HTTP/JSON-->  APIs externas
                                                                  - Open Food Facts (alimentos)
                                                                  - API Ninjas      (atividades)
```

- **Back-end** (`calorias.server`): API HTTP que processa as requisições e
  mantém a base de dados **em memória**, num único `atom`. As transações são
  **mapas** (hash-map) armazenados numa **lista** (vetor). As calorias são
  obtidas de **APIs externas de terceiros**.
- **Front-end** (`calorias.cli`): cliente de linha de comando (desktop) que
  faz entrada/saída com o usuário e consome a API via HTTP/JSON.

### Conceitos de programação funcional aplicados

- **Pureza / efeitos isolados**: a lógica de domínio (`calorias.db`) é pura;
  os efeitos (rede) ficam confinados em `calorias.external` e na fronteira HTTP.
- **Funções de ordem superior**: `map`, `filter`, `reduce`, `partial`, `comp`.
- **Recursão de cauda** (`recur`): laço do menu (`calorias.cli/ciclo`) e
  política de novas tentativas das APIs (`calorias.external/tentar`).
- **Imutabilidade** e gerenciamento de estado via `atom`.
- **Sem** uso de `loop`/`while`/`for`/`doseq`/`dotimes`.

## Estrutura

```
src/calorias/
  db.clj         estado (atom) + consultas puras (período, saldo)
  external.clj   integração com Open Food Facts e API Ninjas
  server.clj     back-end: roteamento HTTP/JSON e handlers
  cli.clj        front-end: menu de linha de comando
```

## Como executar

Requisitos: Clojure CLI (`clj`) e Java 11+.

1. **Back-end** (porta 3000 por padrão):

   ```bash
   clojure -M:backend          # ou: clojure -M:backend 8080
   ```

2. **Front-end** (em outro terminal):

   ```bash
   clojure -M:frontend
   ```

A chave da API Ninjas já vem configurada; pode ser sobrescrita com a
variável de ambiente `API_NINJAS_KEY`. O front-end usa `API_URL` para
localizar o back-end (padrão `http://localhost:3000`).

## API (endpoints)

| Método | Rota         | Corpo / Query                                    | Descrição                         |
|--------|--------------|--------------------------------------------------|-----------------------------------|
| POST   | `/usuario`   | `{altura, peso, idade, sexo}`                    | Cadastra dados pessoais           |
| GET    | `/usuario`   | —                                                | Consulta dados pessoais           |
| POST   | `/consumo`   | `{alimento, quantidade, data}`                   | Registra consumo (ganho)          |
| POST   | `/atividade` | `{atividade, duracao, data}`                     | Registra atividade (perda)        |
| GET    | `/extrato`   | `?inicio=YYYY-MM-DD&fim=YYYY-MM-DD` (opcionais)  | Extrato de transações por período |
| GET    | `/saldo`     | `?inicio=YYYY-MM-DD&fim=YYYY-MM-DD` (opcionais)  | Saldo de calorias por período     |

`quantidade` em gramas; `duracao` em minutos; `data` no formato `YYYY-MM-DD`.

### Exemplos (curl)

```bash
curl -X POST localhost:3000/usuario   -H 'Content-Type: application/json' -d '{"altura":1.78,"peso":80,"idade":29,"sexo":"M"}'
curl -X POST localhost:3000/consumo   -H 'Content-Type: application/json' -d '{"alimento":"banana","quantidade":150,"data":"2026-06-15"}'
curl -X POST localhost:3000/atividade -H 'Content-Type: application/json' -d '{"atividade":"running","duracao":30,"data":"2026-06-15"}'
curl 'localhost:3000/extrato?inicio=2026-06-01&fim=2026-06-30'
curl 'localhost:3000/saldo'
```
