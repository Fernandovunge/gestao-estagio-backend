# Definições da instituição

`/api/instituicao/definicoes` — o que a coordenação define para toda a instituição (vale para todos os anos letivos).

| Método | Quem | O quê |
|---|---|---|
| GET | ADMIN, INSTITUICAO | Lê as definições da instituição do autor |
| PUT | INSTITUICAO | Grava-as |

```json
{ "limiteEstagiariosOrientador": 15 }
```

- `limiteEstagiariosOrientador` (opcional, 1–99): máximo de estágios em preparação e em curso por orientador. O painel da coordenação marca a vermelho quem passa dele. `null` = sem limite.

## Erros

| Código | Mensagem |
|---|---|
| 400 | `O máximo de estagiários por orientador tem de estar entre 1 e 99.` |

## Logótipo

Um só logótipo para todo o sistema (2026-12-29, **V39**): aparece no menu lateral, na entrada e nas páginas públicas, no cabeçalho dos relatórios em PDF e na carta de estágio. Sem logótipo, o ecrã mostra o selo «IN» e os documentos só o nome da instituição. O logótipo que estava na configuração da carta passou para aqui.

| Método | Caminho | Quem | O quê |
|---|---|---|---|
| GET | `/api/publico/identidade` | todos (sem sessão) | Ver [Dados da instituição](#dados-da-instituição). `logotipo` é a versão do logótipo (muda a cada troca), ou `null` se não há |
| GET | `/api/publico/logotipo` | todos (sem sessão) | A imagem (PNG ou JPG), com `Cache-Control: max-age=2592000, public`; 404 se não há. O frontend pede `?v=<versão>`, por isso uma troca aparece logo |
| PUT | `/api/instituicao/logotipo` | INSTITUICAO | multipart `ficheiro`, PNG ou JPG até 1 MB; troca o anterior (o ficheiro antigo é apagado). Devolve a identidade |
| DELETE | `/api/instituicao/logotipo` | INSTITUICAO | Tira o logótipo e apaga o ficheiro. Devolve a identidade, com `logotipo: null` |

| Código | Mensagem |
|---|---|
| 422 | `O logótipo tem de ser uma imagem PNG ou JPG.` |
| 422 | `O ficheiro excede o limite de 1 MB.` |

## Dados da instituição

Desde 2026-12-29 (**V40**). O nome e a sigla mudam-se só na administração, porque saem em todas as cartas e relatórios; os contactos mudam-se na coordenação (Identidade). Todos saem em:

- **cabeçalho dos relatórios em PDF**: «nome — sigla» (antes estava fixo «Instituto Superior de Tecnologias e Gestão — INSUTEC»);
- **rodapé dos relatórios em PDF** e **rodapé da carta**: os contactos que houver, separados por « · »;
- **email semanal às empresas**: o nome no topo;
- **menu, entrada, registo de empresa e ficha de acesso**: a sigla.

```json
{ "logotipo": 42, "nome": "Instituto Superior Politécnico de Ciências e Tecnologias", "sigla": "INSUTEC",
  "email": "estagios@insutec.ao", "telefone": "+244 923 456 789", "morada": "Rua …, Luanda" }
```

| Método | Caminho | Quem | Corpo |
|---|---|---|---|
| PUT | `/api/admin/instituicao` | ADMIN | `{nome, sigla}`, ambos obrigatórios; o nome só com letras (até 150), a sigla só letras (até 30, guardada em maiúsculas). Devolve a identidade |
| PUT | `/api/instituicao/contactos` | INSTITUICAO | `{email, telefone, morada}`, todos opcionais (vazio apaga); o telefone fica `+244 XXX XXX XXX`; morada até 200. Devolve a identidade |

| Código | Mensagem |
|---|---|
| 400 | `Escreva o nome da instituição.` · `Escreva a sigla da instituição.` |
| 400 | `O nome da instituição só pode ter letras, sem algarismos.` · `A sigla só pode ter letras (ex.: INSUTEC).` |
| 400 | `Indique um email válido.` · `O email tem de começar por uma letra.` · a do telefone · `A morada pode ter até 200 caracteres.` |

Quem não tem instituição na conta (o admin) passa a dar com a instituição do sistema sem depender da sigla, que pode mudar.
