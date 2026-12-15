# Segurança — `/api/seguranca`

[← Guia da API](README.md)

| Verbo | Rota | Acesso | Para quê |
|---|---|---|---|
| GET | `/api/seguranca/acessos` | ADMIN | Consultar o registo de logins, falhas, bloqueios e trocas de senha |
| GET | `/api/seguranca/bloqueios` | ADMIN | Bloqueios por falhas de login em curso |

O registo é escrito automaticamente pelo login, pela troca de senha e pela reposição de senha (ver [autenticacao.md](autenticacao.md)). Os registos com mais de **180 dias** são apagados todas as noites às 03:00; na mesma altura saem as tentativas de login que já não contam (última falha com mais de 15 minutos e sem bloqueio em curso).

---

## `GET /api/seguranca/acessos` — Registo de acessos

**Acesso:** só ADMIN.

**Parâmetros (todos opcionais)**

| Parâmetro | Tipo | Regras |
|---|---|---|
| `usuarioId` | número | Só os registos desta conta |
| `identificador` | texto | Contém este texto, sem distinguir maiúsculas (ex.: `coord`) |
| `evento` | enum | Um dos eventos abaixo |
| `ip` | texto | IP exato (ex.: `10.0.0.7`) |
| `desde`, `ate` | data e hora ISO | Ex.: `2026-10-29T00:00:00Z`. Inclusivo. |
| `page`, `size` | número | Página (desde 0) e tamanho (padrão 20, **máximo 100**) |

A ordem é sempre do mais recente para o mais antigo.

**Eventos**

| Evento | Quando |
|---|---|
| `LOGIN_SUCESSO` | Login certo |
| `LOGIN_SENHA_ERRADA` | A conta existe mas a senha está errada |
| `LOGIN_IDENTIFICADOR_DESCONHECIDO` | Nenhuma conta com esse email ou nº de estudante |
| `LOGIN_CONTA_INDISPONIVEL` | Senha certa, mas conta desativada ou bloqueada manualmente |
| `LOGIN_BLOQUEADO` | Tentativa durante um bloqueio por 5 falhas (respondida com 429) |
| `BLOQUEIO_ATIVADO` | A 5.ª falha seguida ativou o bloqueio de 15 minutos |
| `LIMITE_IP` | Um IP passou o limite de pedidos por minuto (um registo por IP, rota e minuto) |
| `SENHA_ALTERADA` | A própria pessoa trocou a senha |
| `SENHA_ALTERACAO_FALHADA` | Senha atual errada ao tentar trocar |
| `SENHA_REPOSTA` | ADMIN ou coordenação gerou uma senha nova. `usuarioId` é a conta alvo; `identificador` é o email de quem repôs. |
| `RELATORIO_EMITIDO` | Um relatório foi descarregado. `usuarioId` é quem o pediu; `identificador` é `empresa:<de>:<ate>:<formato>` (ex.: `empresa:2026-11-23:2026-11-29:pdf`) ou `coordenacao:<tipo>:<anoLetivoId>:<cursoId|todos>:<formato>` (ex.: `coordenacao:pauta:3:todos:xlsx`). Ver [relatorios.md](relatorios.md). |

**Resposta `200 OK`** — uma página:

```json
{
  "content": [
    {
      "id": 41,
      "usuarioId": 2,
      "nomeUsuario": "Coordenação de Estágios",
      "identificador": "coord@insutec.ao",
      "evento": "BLOQUEIO_ATIVADO",
      "ip": "10.0.0.7",
      "userAgent": "Mozilla/5.0 ...",
      "criadoEm": "2026-10-29T09:12:44.120Z"
    }
  ],
  "totalElements": 1,
  "totalPages": 1,
  "size": 20,
  "number": 0
}
```

| Campo | Significado |
|---|---|
| `usuarioId`, `nomeUsuario` | A conta envolvida; `null` quando o identificador não corresponde a nenhuma conta |
| `identificador` | O que foi escrito no login (em minúsculas) |
| `ip`, `userAgent` | De onde veio o pedido (o navegador é cortado a 300 caracteres) |

**Erros**

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `O pedido contém dados em falta ou num formato inválido.` | `evento` desconhecido ou data mal escrita |
| 401 | (sem corpo) | Sem token |
| 403 | `Não tem permissão para executar esta operação.` | Conta que não é ADMIN |

**Como testar**

1. Errar a senha de uma conta 5 vezes.
2. Como ADMIN: `GET /api/seguranca/acessos?evento=BLOQUEIO_ATIVADO` → aparece o bloqueio com o IP.
3. `GET /api/seguranca/acessos?identificador=<parte do email>` → aparecem as 5 falhas.
4. A mesma rota com o token da coordenação → 403.

---

## `GET /api/seguranca/bloqueios` — Bloqueios em curso

**Acesso:** só ADMIN. Os que terminam mais tarde primeiro.

```json
[ { "identificador": "coord@insutec.ao", "usuarioId": 2, "nomeUsuario": "Coordenação de Estágios",
    "falhas": 5, "bloqueadoAte": "2026-11-04T09:19:00Z", "ultimoIp": "10.0.0.7", "navegador": "Firefox/140.0" } ]
```

| Campo | Significado |
|---|---|
| `identificador` | O que foi escrito no login (email ou nº de estudante, em minúsculas) |
| `usuarioId`, `nomeUsuario` | A conta encontrada pelo email ou pelo nº de estudante; `null` se não houver |
| `falhas` | Falhas que causaram o bloqueio (a contagem guardada recomeça quando o bloqueio é ativado; nesse caso mostra o limite, 5) |
| `ultimoIp`, `navegador` | Do registo de acessos mais recente desse identificador |

O bloqueio termina sozinho na hora indicada; repor a senha termina-o já.