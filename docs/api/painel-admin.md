# Painel do ADMIN — `/api/painel/admin`

[← Guia da API](README.md)

| Verbo | Rota | Acesso | Para quê |
|---|---|---|---|
| GET | `/api/painel/admin` | ADMIN | Todos os números do painel numa chamada |
| GET | `/api/painel/admin/emails-falhados` | ADMIN | Emails de aviso que falharam nos últimos 7 dias |

## `GET /api/painel/admin`

```json
{
  "empresas": { "porAprovar": 3, "ativas": 14, "desativadas": 1, "rejeitadas": 1, "externas": 5,
                "maisAntiga": { "id": 1, "nome": "Tech Angola", "desde": "2026-10-30T09:00:00Z" },
                "porAprovarUltimos7Dias": [1, 1, 1, 2, 2, 2, 3] },
  "contas": { "ativasPorPapel": { "ADMIN": 1, "EMPRESA": 5, "ESTUDANTE": 118, "INSTITUICAO": 2, "ORIENTADOR": 9, "SUPERVISOR": 14 },
              "ativas": 149, "inativas": 3, "bloqueadasAgora": 2, "novasEstaSemana": 6, "adminsAtivos": 1,
              "ativasUltimos7Dias": [142, 143, 144, 145, 146, 147, 149] },
  "acessos": { "falhas24h": 14, "bloqueios24h": 1, "limitesIp24h": 0, "mediaFalhasDiaria7Dias": 5.0,
               "falhasPorHora24h": [1, 1, 0, …24 valores], "falhasPorDia7Dias": [4, 3, 5, 4, 6, 5, 14] },
  "email": { "ligado": true, "enviados7Dias": 41, "falhados7Dias": 2, "naFila": 0, "ultimoEnvio": "2026-11-04T09:57:00Z" },
  "ia": { "ligada": true, "servico": "DISPONIVEL", "modelo": "…", "vetores": { "PENDENTE": 3, "ATUALIZADO": 120, "SEM_TEXTO": 2, "ERRO": 0 } },
  "falhasEmAberto": 1
}
```

| Campo | Como se calcula |
|---|---|
| Séries de 7 dias | 6 dias atrás … hoje, **dias de Luanda** (um registo às 23:30 UTC já conta no dia seguinte) |
| `falhasPorHora24h` | 24 posições, da hora mais antiga (24 h atrás) até agora |
| "Falhas" | Senha errada, conta desconhecida, conta indisponível e tentativa durante um bloqueio |
| `porAprovarUltimos7Dias` | **Aproximação:** registadas até ao fim do dia e ainda não aprovadas nesse momento |
| `ativasUltimos7Dias` | **Aproximação:** contas ativas hoje criadas até ao fim de cada dia (não há histórico de ativações) |
| `bloqueadasAgora` | Bloqueios em curso que correspondem a uma conta (ver [seguranca.md](seguranca.md)) |
| `externas` | Empresas dos estágios externos (sem conta) |
| `email.ultimoEnvio` | Criação do aviso mais recente cujo email foi enviado |
| `ia` | Igual a `GET /api/ia/estado` |
| `falhasEmAberto` | Falhas em segundo plano por resolver (ver [falhas.md](falhas.md)) |

## `GET /api/painel/admin/emails-falhados`

Até 50, mais recentes primeiro:

```json
[ { "id": 41, "para": "ana@insutec.ao", "tipo": "REGISTO_DEVOLVIDO", "titulo": "Registo devolvido",
    "criadaEm": "2026-11-03T16:20:00Z", "tentativas": 3 } ]
```

O aviso continua no sino da pessoa; só o email não seguiu ([notificacoes.md](notificacoes.md)).

## Como testar

`bash scripts/e2e-admin.sh` (22 passos, email desligado).
