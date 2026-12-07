# API de Cobranças Pix

![CI](https://github.com/JezielCarmo/pix-charges-api/actions/workflows/ci.yml/badge.svg)

API REST que gera cobranças Pix com o **"Pix copia e cola"** e o **QR Code** no padrão do Banco Central, acompanha o ciclo de vida de cada cobrança e avisa o sistema do lojista por **webhook assinado** quando ela é paga, expira ou é cancelada.

O foco do projeto são os cuidados que um sistema de pagamentos precisa ter: não cobrar duas vezes, não confirmar o que não aconteceu e não deixar um aviso ser forjado.

> Projeto de estudo e portfólio. O pagamento é simulado por um endpoint, já que não há integração real com um PSP.

## Demo online

**Swagger: https://pix-charges-api.onrender.com/docs**

![Swagger da API de Cobranças Pix](docs/images/swagger.png)

Dá para testar direto pelo navegador, sem instalar nada:

1. Em `POST /charges`, clique em **Try it out**, informe qualquer texto em `Idempotency-Key` e um valor em `amount` (ex.: `25.50`).
2. Copie o `id` da resposta e abra `https://pix-charges-api.onrender.com/charges/{id}/qrcode` para ver o QR Code.
3. Em `POST /charges/{id}/pay`, simule o pagamento; repetir a chamada devolve `409`.

> Hospedada no plano gratuito do Render (API) com banco no Neon. A instância dorme após 15 minutos sem uso, então **o primeiro acesso pode levar de 1 a 3 minutos**; depois disso responde normalmente. A chave Pix é de exemplo: não pague o QR Code de verdade.

## Stack

Java 17 · Spring Boot 3 · Spring Data JPA · PostgreSQL 16 · Flyway · ZXing · springdoc (Swagger) · JUnit 5 · Testcontainers · Docker Compose · GitHub Actions

## Como funciona

```mermaid
sequenceDiagram
    participant L as Sistema do lojista
    participant A as API de Cobranças
    participant DB as PostgreSQL
    participant P as PSP (simulado)

    L->>A: POST /charges + Idempotency-Key
    A->>DB: grava cobrança PENDING (chave única)
    A-->>L: 201 · copia e cola + link do QR Code
    Note over L,A: repetir a mesma requisição devolve a mesma cobrança (200)
    P->>A: POST /charges/{id}/pay
    A->>DB: PENDING → PAID (com controle de versão)
    A--)L: webhook assinado (HMAC-SHA256), só depois do commit
```

### Ciclo de vida

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> PAID: pagamento confirmado
    PENDING --> EXPIRED: venceu (job a cada minuto ou pagamento atrasado)
    PENDING --> CANCELLED: cancelada pelo lojista
    PAID --> [*]
    EXPIRED --> [*]
    CANCELLED --> [*]
```

Só `PENDING` aceita mudanças. Qualquer outra transição responde `409 Conflict`.

## Decisões técnicas

| Problema | Solução |
| --- | --- |
| Rede instável faz o cliente reenviar a requisição e criar duas cobranças | **Idempotência** pelo cabeçalho `Idempotency-Key`: a mesma chave devolve a cobrança original. A mesma chave com outro corpo é recusada (`422`). |
| Duas requisições idênticas chegando ao mesmo tempo | A constraint `UNIQUE` do banco decide quem ganha; a perdedora lê e devolve a cobrança criada pela outra. |
| Duas confirmações simultâneas do mesmo pagamento | **Lock otimista** (`@Version`) na cobrança: só uma transição é gravada. |
| Avisar o lojista de algo que sofreu rollback | Webhook disparado com `@TransactionalEventListener(AFTER_COMMIT)`, em thread separada, com até 3 tentativas e espera crescente. |
| Alguém forjar ou reenviar um webhook | Assinatura **HMAC-SHA256** sobre `timestamp.corpo`, enviada em `X-Webhook-Signature` com `X-Webhook-Timestamp`. Quem recebe confere em tempo constante e recusa timestamps antigos. |
| Pagamento chegando depois do vencimento | A cobrança é marcada como `EXPIRED` (e isso é salvo) e o pagamento é recusado. |
| Cobranças vencidas paradas como pendentes | Job agendado expira em lotes, usando um **índice parcial** só das pendentes. |
| Testar regras que dependem de tempo | `Clock` injetável; nos testes o relógio é avançado sem esperar. |
| Erros inconsistentes | Respostas no padrão **RFC 7807** (`application/problem+json`). |

### O BR Code

O "copia e cola" segue o formato **EMV-MPM** do Manual de Padrões para Iniciação do Pix: campos `ID + tamanho + valor`, com a chave Pix no campo 26, o valor no 54, o `txid` no 62 e, no fim, o **CRC16-CCITT** do conteúdo (campo 63). Nomes e cidades têm acentos removidos e são cortados no limite do padrão.

O teste `BrCodeBuilderTest` reproduz exatamente o exemplo oficial do manual do Banco Central, incluindo o CRC `1D3D`.

## Rodando

Com Docker:

```bash
docker compose up --build
```

A API sobe em `http://localhost:8080` e a documentação interativa (Swagger) em `http://localhost:8080/docs`.

Para rodar fora do Docker, suba só o banco (`docker compose up db`) e execute `./mvnw spring-boot:run` (o Maven Wrapper baixa o Maven sozinho, não precisa instalar).

### Testes

```bash
./mvnw verify
```

Os testes de integração sobem um PostgreSQL real com Testcontainers (precisa de Docker) e exercitam a API de ponta a ponta, incluindo o recebimento e a verificação do webhook.

## Exemplos

Criar uma cobrança:

```bash
curl -i -X POST http://localhost:8080/charges \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: pedido-1042" \
  -d '{"amount": 49.90, "description": "Pedido 1042", "expiresInSeconds": 1800}'
```

```json
{
  "id": "6f1c2a1e-8d4b-4c3e-9b7a-2f5e1d0c9a88",
  "txid": "6f1c2a1e8d4b4c3e9b7a2f5e1d0c9a88",
  "amount": 49.90,
  "description": "Pedido 1042",
  "status": "PENDING",
  "pixCopyPaste": "00020126...6304ABCD",
  "qrCodeUrl": "/charges/6f1c2a1e-8d4b-4c3e-9b7a-2f5e1d0c9a88/qrcode",
  "createdAt": "2026-12-06T12:00:00Z",
  "expiresAt": "2026-12-06T12:30:00Z",
  "paidAt": null
}
```

Demais operações:

| Método | Rota | O que faz |
| --- | --- | --- |
| `GET` | `/charges/{id}` | Consulta a cobrança |
| `GET` | `/charges/{id}/qrcode` | QR Code em PNG |
| `POST` | `/charges/{id}/pay` | Simula a confirmação do pagamento |
| `POST` | `/charges/{id}/cancel` | Cancela uma cobrança pendente |
| `POST` | `/charges/expire-overdue` | Força a expiração das vencidas |

### Recebendo o webhook

Defina `WEBHOOK_URL` e `WEBHOOK_SECRET`. Cada evento chega assim:

```http
POST /seu-endpoint
X-Webhook-Timestamp: 1796551500
X-Webhook-Signature: sha256=5d41402abc4b2a76b9719d911017c592...
X-Webhook-Id: 6f1c2a1e-...:PAID

{"chargeId":"6f1c2a1e-...","txid":"6f1c2a1e...","amount":49.90,"status":"PAID","occurredAt":"2026-12-06T12:05:00Z"}
```

Para validar, calcule `HMAC-SHA256(segredo, timestamp + "." + corpo)` e compare com a assinatura recebida.

## Configuração

| Variável | Padrão |
| --- | --- |
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/pix` |
| `DATABASE_USER` / `DATABASE_PASSWORD` | `pix` / `pix` |
| `PIX_KEY` | chave de exemplo do manual do BC |
| `PIX_MERCHANT_NAME` / `PIX_MERCHANT_CITY` | `Loja Exemplo` / `Goiania` |
| `WEBHOOK_URL` | vazio (webhook desligado) |
| `WEBHOOK_SECRET` | `troque-este-segredo` |

## Próximos passos

- Outbox transacional para garantir a entrega do webhook mesmo se a aplicação cair entre o commit e o envio.
- Cobrança com vencimento (Pix Cobrança com data) e multa e juros.
- Autenticação por lojista (multi-tenant) e rate limiting.
- Métricas de cobranças criadas, pagas e expiradas com Micrometer.

---

Feito por [Jeziel Souza do Carmo](https://www.linkedin.com/in/jeziel-carmo-6b1296304).
