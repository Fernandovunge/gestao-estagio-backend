# Vagas — `/api/vagas`

[← Guia da API](README.md)

A empresa cria a vaga em **rascunho**, publica-a e, mais tarde, encerra-a. Ciclo em [4. Fluxos](../04-fluxos.md#46-vaga-ciclo-de-vida).

| Verbo | Rota | Acesso | Para quê |
|---|---|---|---|
| POST | `/api/vagas` | EMPRESA | Criar (rascunho) |
| PATCH | `/api/vagas/{id}/publicar` | EMPRESA | Publicar |
| PATCH | `/api/vagas/{id}/encerrar` | EMPRESA | Encerrar |
| GET | `/api/vagas/minhas` | EMPRESA | Todas as vagas da empresa (qualquer estado) |
| GET | `/api/vagas/minhas/{id}` | EMPRESA (dona) | Uma vaga da empresa, em qualquer estado |
| PUT | `/api/vagas/{id}` | EMPRESA (dona) | Editar (Fase 4 C) |
| GET | `/api/vagas/{id}/alteracoes` | EMPRESA (dona) | Histórico das alterações de uma vaga publicada |
| GET | `/api/vagas` | ESTUDANTE, EMPRESA, INSTITUICAO, ADMIN | Vagas publicadas |
| GET | `/api/vagas/{id}` | ESTUDANTE, EMPRESA, INSTITUICAO, ADMIN | Ver uma vaga publicada |
| PUT | `/api/vagas/{id}/competencias` | EMPRESA (dona) | Competências pedidas (Fase 3) |
| PUT | `/api/vagas/{id}/cursos-alvo` | EMPRESA (dona) | Cursos a que a vaga se destina (Fase 3) |
| GET | `/api/vagas/recomendadas` | ESTUDANTE | Recomendações — ver [ia.md](ia.md) |
| GET | `/api/vagas/{id}/compatibilidade` | ESTUDANTE | Compatibilidade — ver [ia.md](ia.md) |

### Formato de uma vaga (`VagaResponse`)

```json
{
  "id": 3,
  "empresaId": 1,
  "nomeEmpresa": "Tech Angola",
  "titulo": "Estágio Backend Java",
  "descricao": "Desenvolvimento de APIs REST.",
  "requisitos": "Java, Spring Boot, SQL",
  "areaFormacao": "Engenharia Informática",
  "modalidade": "HIBRIDO",
  "localizacao": "Luanda",
  "numeroVagas": 2,
  "dataPublicacao": "2026-10-27T13:00:00Z",
  "dataLimiteCandidatura": "2026-12-31",
  "estado": "PUBLICADA",
  "criadoEm": "2026-10-27T12:50:00Z",
  "atualizadoEm": "2026-10-27T13:00:00Z",
  "competencias": [
    { "competenciaId": 7, "nome": "Java", "obrigatoria": true, "nivelMinimo": 3 }
  ],
  "cursosAlvo": [ { "id": 1, "nome": "Engenharia Informática" } ],
  "soCursosIndicados": false,
  "anoMinimo": 4,
  "modalidadeExigida": false
}
```

`soCursosIndicados`, `anoMinimo` e `modalidadeExigida` são os **requisitos obrigatórios** (2026-12-10, fase de
elegibilidade da monografia): quem não os cumpre vê a vaga mas não se pode candidatar, e a vaga não lhe aparece nas
recomendações (ver [ia.md](ia.md#as-três-fases-monografia-252)).

`estado`: `RASCUNHO`, `PUBLICADA`, `ENCERRADA` (`CANCELADA` existe mas ainda não tem rota). `dataPublicacao` é `null` em rascunho.

`planoBase` (2026-11-16; **desde 2026-11-20 só nas rotas da empresa** — `/vagas/minhas…`, `PUT/POST` da empresa e `plano-base`): resumo do Plano Base escolhido — `modeloId`, `objetivoGeral`, `objetivosEspecificos[]`, `competencias[]` e `fases[]`. Nas rotas públicas (`GET /api/vagas`, `GET /api/vagas/{id}`, recomendações) a chave **não aparece**: o plano é interno até o estágio estar formalizado.

---

## `POST /api/vagas` — Criar

**Acesso:** EMPRESA, com a empresa **aprovada e ativa**.

| Campo | Tipo | Obrigatório | Regras |
|---|---|---|---|
| `titulo` | texto | sim | Máx. 180 |
| `descricao` | texto | sim | |
| `requisitos` | texto | não | |
| `areaFormacao` | texto | sim | Máx. 120 |
| `modalidade` | texto | sim | `PRESENCIAL`, `REMOTO` ou `HIBRIDO` (aceita minúsculas; é guardado em maiúsculas) |
| `localizacao` | texto | não | Máx. 180 |
| `numeroVagas` | número | sim | 1 a 10000 |
| `dataLimiteCandidatura` | data | sim | `AAAA-MM-DD`, hoje ou futura |
| `soCursosIndicados` | boolean | não | Requisito obrigatório: só aceitar os cursos-alvo. Omitido = `false`. Sem cursos-alvo não exclui ninguém |
| `anoMinimo` | número | não | Requisito obrigatório: ano curricular mínimo, 1 a 5 (`O ano mínimo deve estar entre 1 e 5.`). Omitido = qualquer ano |
| `modalidadeExigida` | boolean | não | Requisito obrigatório: a modalidade não é negociável (exclui quem só quer remoto e não aceita deslocar-se). Omitido = `false` |

```json
{
  "titulo": "Estágio Backend Java",
  "descricao": "Desenvolvimento de APIs REST.",
  "requisitos": "Java, Spring Boot, SQL",
  "areaFormacao": "Engenharia Informática",
  "modalidade": "HIBRIDO",
  "localizacao": "Luanda",
  "numeroVagas": 2,
  "dataLimiteCandidatura": "2026-12-31"
}
```

**Resposta `201 Created`:** `VagaResponse` com `estado: "RASCUNHO"`.

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `O título é obrigatório.` / `A descrição é obrigatória.` / `A área de formação é obrigatória.` / `A modalidade é obrigatória.` / `O número de vagas é obrigatório.` / `Deve existir pelo menos uma vaga.` / `O número de vagas é demasiado elevado.` / `A data-limite é obrigatória.` / `A data-limite não pode estar no passado.` | Validação |
| 400 | `O pedido contém dados em falta ou num formato inválido.` | Data mal escrita (ex.: `31/12/2026`) |
| 403 | `O utilizador autenticado não está associado a uma empresa.` | Conta EMPRESA sem empresa |
| 422 | `Modalidade inválida. Utilize PRESENCIAL, REMOTO ou HIBRIDO.` | Modalidade desconhecida |
| 422 | `A empresa está inativa e não pode publicar vagas.` | Empresa desativada |
| 422 | `A empresa precisa de estar aprovada para publicar vagas.` | Empresa não aprovada |

## `PATCH /api/vagas/{id}/publicar` — Publicar

**Acesso:** EMPRESA dona da vaga. **Corpo:** nenhum. **Resposta `200 OK`:** a vaga com `estado: "PUBLICADA"` e `dataPublicacao` preenchida.

| Código | Mensagem | Quando |
|---|---|---|
| 403 | `Não tem autorização para gerir esta vaga.` | Vaga de outra empresa |
| 404 | `Não foi encontrada uma vaga com o identificador 3.` | ID inexistente |
| 422 | `Só é possível publicar vagas que estejam em rascunho.` | Não está em rascunho |
| 422 | `Não é possível publicar uma vaga cuja data-limite já passou.` | Data-limite no passado |
| 422 | `A empresa está inativa…` / `A empresa precisa de estar aprovada…` | Estado da empresa |

## `PUT /api/vagas/{id}` — Editar

**Acesso:** EMPRESA dona da vaga (outra empresa ou inexistente → 404 `Vaga não encontrada.`). **Corpo:** os campos do `POST /api/vagas`, `confirmarCriticas` (opcional) e, também opcionais, `competencias` (a lista do `PUT …/competencias`) e `cursoIds` (a lista do `PUT …/cursos-alvo`). Com as listas, tudo é gravado **na mesma transação**: um só 409 com todos os `camposCriticos` (incluindo `competencias` quando mudam as obrigatórias e `cursosAlvo`) e **um só aviso** por candidato. Sem as listas (`null`), as competências e os cursos não mudam.

| Estado | O que se pode mudar |
|---|---|
| `RASCUNHO` | Tudo, com as validações do criar |
| `PUBLICADA` | **Simples** (gravam logo): `descricao`, `localizacao`, `dataLimiteCandidatura` (só adiar), `numeroVagas` (nunca abaixo de ofertas pendentes + confirmadas). **Críticos:** `titulo`, `requisitos`, `areaFormacao`, `modalidade`, `soCursosIndicados`, `anoMinimo`, `modalidadeExigida` |
| `ENCERRADA` / `CANCELADA` | Nada |

Críticos numa vaga publicada com candidaturas ativas (`SUBMETIDA`, `EM_ENTREVISTA`, `APROVADA`) sem `"confirmarCriticas": true` → **409** e nada é gravado:

```json
{ "mensagem": "Estas alterações vão ser comunicadas aos candidatos ativos.", "camposCriticos": ["titulo", "modalidade"], "candidatosAtivos": 4 }
```

Numa vaga publicada, cada campo que mudou fica no histórico. Quando mudam os requisitos obrigatórios (ou os
cursos-alvo), a elegibilidade das candidaturas ativas é recalculada logo: quem deixou de cumprir **mantém a
candidatura**, mas passa para o fim da lista da empresa, sem percentagem, com «Não cumpre: …».
**Resposta `200 OK`:** a `VagaResponse`.

| Código | Mensagem | Quando |
|---|---|---|
| 422 | `Não é possível alterar uma vaga encerrada.` | Encerrada ou cancelada |
| 422 | `A data-limite só pode ser adiada.` | Publicada, com a data antes da atual |
| 422 | `A data-limite de candidatura não pode estar no passado.` | Rascunho com a data no passado |
| 422 | `Não pode ter menos lugares do que ofertas e confirmações (3).` | Publicada |
| 422 | `Modalidade inválida. Utilize PRESENCIAL, REMOTO ou HIBRIDO.` | |

## `GET /api/vagas/{id}/alteracoes` — Histórico

**Acesso:** EMPRESA dona. Da mais recente para a mais antiga; só as vagas publicadas têm linhas.

```json
[ { "campo": "modalidade", "antes": "REMOTO", "depois": "PRESENCIAL", "alteradoPor": { "id": 5, "nome": "Rita RH" }, "alteradoEm": "2026-11-06T10:00:00Z" } ]
```

`campo`: `titulo`, `descricao`, `requisitos`, `areaFormacao`, `modalidade`, `localizacao`, `numeroVagas`, `dataLimiteCandidatura`, `competencias`, `cursosAlvo`, `soCursosIndicados` (`Sim`/`Não`), `anoMinimo` (`4.º ano`, `Qualquer ano`), `modalidadeExigida` (`Sim`/`Não`).

## `PATCH /api/vagas/{id}/encerrar` — Encerrar

**Acesso:** EMPRESA dona. **Resposta `200 OK`:** `estado: "ENCERRADA"`. A vaga deixa de aparecer na lista pública.

| Código | Mensagem | Quando |
|---|---|---|
| 403 | `Não tem autorização para gerir esta vaga.` | Vaga de outra empresa |
| 404 | `Não foi encontrada uma vaga com o identificador …` | |
| 422 | `Só é possível encerrar uma vaga publicada.` | Não está publicada |

## `GET /api/vagas/minhas` — As minhas vagas

**Acesso:** EMPRESA. Todas as vagas da empresa, em qualquer estado. [Paginação](README.md#6-paginação): 20 por página por omissão.


**Fase 4 C:** filtro opcional `?estado=RASCUNHO|PUBLICADA|ENCERRADA`; da mais recente para a mais antiga. Cada vaga traz `candidaturas` — o funil, calculado numa só consulta agrupada para a página:

```json
"candidaturas": { "porAnalisar": 3, "entrevista": 2, "oferta": 1, "confirmadas": 1 }
```

`porAnalisar` = `SUBMETIDA`, `entrevista` = `EM_ENTREVISTA`, `oferta` = `APROVADA`, `confirmadas` = `CONFIRMADA`. Nas outras rotas de vagas o campo vem `null`.

## `GET /api/vagas` — Vagas publicadas

**Acesso:** ESTUDANTE, EMPRESA, INSTITUICAO, ADMIN.
Só as vagas **abertas a candidaturas**: **PUBLICADAS**, de empresas **aprovadas e ativas**, **dentro do prazo** e com **pelo menos um lugar livre** — os lugares menos as candidaturas que os ocupam (ofertas por responder e confirmações). Quando uma oferta expira ou é recusada, o lugar liberta-se e a vaga volta a aparecer (2026-12-05). [Paginação](README.md#6-paginação): 20 por página; sugestão `?sort=dataPublicacao,desc`.

## `GET /api/vagas/{id}` — Ver uma vaga publicada

**Acesso:** ESTUDANTE, EMPRESA, INSTITUICAO, ADMIN. **Resposta `200 OK`:** `VagaResponse`.

| Código | Mensagem | Quando |
|---|---|---|
| 404 | `A vaga não está disponível para consulta pública.` | Vaga em rascunho/encerrada, ou empresa inativa/não aprovada (também para a própria empresa: usar `/minhas`) |
| 404 | `Não foi encontrada uma vaga com o identificador …` | ID inexistente |

**Como testar:** como empresa, criar → `GET /api/vagas/{id}` → 404 (rascunho) → publicar → como estudante, `GET /api/vagas` → aparece → encerrar → desaparece.

---

## `PUT /api/vagas/{id}/plano-base` — Plano Base mostrado aos candidatos (2026-11-16)

EMPRESA. Corpo `{ "planoModeloId": 3 }`; `planoModeloId: null` retira-o. Devolve a `VagaResponse`.

- O modelo tem de ser da empresa, ativo e completo → 422 `Escolha um Plano Base ativo e completo da sua empresa.`
- **Desde 2026-11-20 o Plano Base é interno:** o candidato não o vê, por isso trocá-lo ou retirá-lo numa vaga publicada com candidatos **não é crítico** (sem 409, sem registo em `/alteracoes`, sem aviso). O campo `confirmarCriticas` deixou de existir neste pedido (um pedido que o envie recebe 400).
- Quando o estágio desta vaga recebe as datas pela primeira vez, o plano é aplicado sozinho.

## `PUT /api/vagas/{id}/competencias` — Competências pedidas (Fase 3)

**Acesso:** EMPRESA dona da vaga (outra empresa → 404). A vaga tem de estar em `RASCUNHO` ou `PUBLICADA`.
Substitui a lista inteira; lista vazia apaga. Usadas na [compatibilidade](ia.md).

```json
{ "competencias": [
    { "competenciaId": 7, "obrigatoria": true,  "nivelMinimo": 3 },
    { "competenciaId": 9, "obrigatoria": false, "nivelMinimo": 2 } ] }
```

| Campo | Regras |
|---|---|
| `competenciaId` | Do catálogo (`GET /api/competencias?termo=`) |
| `obrigatoria` | `true` conta a dobrar na compatibilidade |
| `nivelMinimo` | 1–5 |

**Resposta 200:** a lista gravada, por ordem do nome. **Erros:**

| Código | Mensagem |
|---|---|
| 400 | `Pode indicar no máximo 30 competências.` · `O nível mínimo deve estar entre 1 e 5.` |
| 404 | `Vaga não encontrada.` (não existe ou é de outra empresa) |
| 422 | `Não é possível alterar uma vaga encerrada.` · `Competência 99 não existe.` · `Competência repetida: Java.` |


**Fase 4 C — numa vaga publicada:** mexer nas **competências obrigatórias** (acrescentar, tirar, nível, obrigatoriedade) é uma alteração **crítica**; só as desejáveis são simples. Com candidaturas ativas e sem `?confirmarCriticas=true` → **409** com `camposCriticos: ["competencias"]` (formato em [Editar](#put-apivagasid--editar)). Com a confirmação, os candidatos ativos recebem `VAGA_ALTERADA` (ver [notificacoes.md](notificacoes.md)). A alteração fica no histórico (`"Java (obrigatória, 3), Docker (2)"`).

## `PUT /api/vagas/{id}/cursos-alvo` — Cursos-alvo (Fase 3)

Mesmo acesso e regras de estado. `{ "cursoIds": [1, 4] }` (no máximo 30; vazia apaga).
Um estudante de um curso-alvo tem 100 % no alinhamento académico.
**Resposta 200:** `[{ "id": 1, "nome": "Engenharia Informática" }]`.
**Erros:** 404 como acima · 422 `Curso 8 não existe ou está inativo.`


**Fase 4 C — numa vaga publicada:** mudar os cursos-alvo é **crítico**: com candidaturas ativas e sem `?confirmarCriticas=true` → **409** com `camposCriticos: ["cursosAlvo"]`; com a confirmação, os candidatos ativos são avisados. Fica no histórico (nomes separados por vírgula).

## Website da empresa (2026-11-21)

As respostas da vaga trazem `websiteEmpresa` quando a empresa o indicou (omitido quando não existe), também nas rotas públicas: o estudante vê-o antes de se candidatar.
