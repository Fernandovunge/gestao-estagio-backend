# Rotas da API — Gestão de Estágios INSUTEC

Guia para testar tudo o que está implementado até à Fase 2 (contas, perfis, documentos e candidaturas).

- **URL base:** `http://localhost:8080` (porta em `SERVER_PORT` no `.env`)
- **Formato:** JSON, exceto o envio de ficheiros (`multipart/form-data`) e os downloads (PDF)
- **Teste automático de tudo:** `bash scripts/e2e-fase1.sh` e `bash scripts/e2e-fase2.sh` correm os percursos completos numa base temporária e apagam-na no fim
- **Detalhe completo de cada módulo:** pasta [`docs/api/`](docs/api/README.md)

---

## 1. Como começar

1. Arrancar a aplicação: `./mvnw spring-boot:run` (ou pelo IDE).
2. O primeiro admin é criado no arranque a partir de `BOOTSTRAP_ADMIN_EMAIL` / `BOOTSTRAP_ADMIN_SENHA` do `.env`.
3. Fazer login, guardar o `token` e enviá-lo em todas as rotas protegidas:

```
Authorization: Bearer <token>
```

### Exemplo com curl

```bash
API=http://localhost:8080/api

# Login (identificador = email ou nº de estudante)
curl -s -X POST $API/auth/login -H 'Content-Type: application/json' \
  -d '{"identificador":"admin@insutec.ao","senha":"SenhaDoEnv"}'

TOKEN=eyJ...   # copiar o "token" da resposta

curl -s $API/me -H "Authorization: Bearer $TOKEN"
```

### Troca de senha obrigatória

Todas as contas criadas por outra pessoa (coordenação, orientador, supervisor, estudante) e o admin inicial começam com `alteracaoSenhaObrigatoria: true`.

**Enquanto a senha não for trocada, todas as rotas dão 403**, exceto `POST /api/auth/alterar-senha`. A troca devolve um token novo, que é o que se usa a partir daí.

### Tempo de sessão

O token dura 1 hora (`app.jwt.expiracao`). Uma conta desativada fica bloqueada logo no pedido seguinte, mesmo com o token ainda válido.

---

## 2. Papéis

| Papel | Quem é | Como se cria |
|---|---|---|
| `ADMIN` | Administrador do sistema | Automaticamente no arranque (`.env`) |
| `INSTITUICAO` | Coordenação de estágios do INSUTEC | ADMIN → `POST /api/usuarios/instituicao` |
| `ORIENTADOR` | Docente que orienta estágios | ADMIN/INSTITUICAO → `POST /api/orientadores` |
| `ESTUDANTE` | Estudante | ADMIN/INSTITUICAO → `POST /api/estudantes` |
| `EMPRESA` | Responsável pela empresa | Registo público → aprovação do ADMIN → ativação por convite |
| `SUPERVISOR` | Funcionário da empresa | EMPRESA → `POST /api/empresas/me/supervisores` |

As contas criadas por outra pessoa recebem uma **senha temporária** de 12 caracteres, que aparece **uma única vez** na resposta (`senhaTemporaria`).

---

## 3. Respostas de erro

Todos os erros têm o formato `{"mensagem": "..."}`.

| Código | Quando |
|---|---|
| 400 | Dados inválidos ou em falta (validação, JSON mal formado, campo multipart em falta) |
| 401 | Sem token, token inválido/expirado, ou credenciais erradas no login |
| 403 | Papel sem permissão, troca de senha pendente, conta desativada, ou recurso de outra empresa |
| 404 | Não existe (ou pertence a outra instituição/empresa) |
| 409 | Duplicado (email, NIF, nome de curso…) ou conflito entre pedidos simultâneos |
| 413 | Ficheiro acima de 5 MB |
| 422 | Regra de negócio (ex.: documento já validado, PDF inválido, link sem https) |

## 4. Paginação

As rotas que devolvem listas paginadas aceitam `?page=0&size=10&sort=campo,asc`. A resposta traz `content` (os itens), `totalElements`, `totalPages`, `number` (página atual) e `size`.

---

## 5. Percurso de teste recomendado

Esta ordem testa tudo de ponta a ponta, e cada passo usa o anterior:

1. **ADMIN:** login → `alterar-senha` → criar conta INSTITUICAO
2. **INSTITUICAO:** login com a senha temporária → `alterar-senha` → criar curso → criar orientador → criar estudante → criar tipos de documento
3. **ESTUDANTE:** login com o nº de estudante e a senha temporária → `alterar-senha` → preencher o perfil → competências → CV → documentos
4. **INSTITUICAO:** fila de pendentes → validar em lote / rejeitar
5. **ESTUDANTE:** reenviar o rejeitado → ver o perfil com 100% e `documentosValidados: true`
6. **ORIENTADOR:** login → ver o perfil e o CV do estudante
7. **EMPRESA:** registar → ADMIN aprova → ativar conta com o token do convite → login → criar vaga → publicar → criar supervisor
8. **SUPERVISOR:** login → `alterar-senha` → `GET /api/me`
9. **ADMIN:** gestão central de contas (`/api/usuarios`)
10. **ESTUDANTE → EMPRESA → ESTUDANTE:** candidatar-se → entrevista → aprovar com prazo → confirmar (secção 19)

---

## 6. Autenticação — `/api/auth`

| Método | Rota | Acesso | Corpo |
|---|---|---|---|
| POST | `/api/auth/login` | Público | `{"identificador":"email ou nº estudante","senha":"..."}` |
| POST | `/api/auth/alterar-senha` | Autenticado | `{"senhaAtual":"...","novaSenha":"..."}` (8 a 72 caracteres) |
| POST | `/api/auth/redefinir-senha` | Público | `{"token":"...","novaSenha":"..."}` — link de redefinição recebido por email (ADMIN), uso único, 24 h |

A resposta das duas é `{token, tipoToken, expiracaoEmSegundos, alteracaoSenhaObrigatoria, papeis}`.

- O email não distingue maiúsculas/minúsculas, e o nº de estudante também não.
- A nova senha tem de ser diferente da atual.

## 7. Utilizador autenticado — `/api/me`

| Método | Rota | Acesso | O que devolve |
|---|---|---|---|
| GET | `/api/me` | Autenticado | `id, nomeCompleto, email, papeis, instituicao` e o perfil do papel: `estudante` (perfil completo), `orientador`, `supervisor`, `empresa`. Os campos que não se aplicam ao papel vêm a `null` |

---

## 8. Gestão de contas (admin) — `/api/usuarios`

| Método | Rota | Acesso | Notas |
|---|---|---|---|
| GET | `/api/usuarios?papel=&termo=&ativa=` | ADMIN | Lista paginada de todas as contas. `papel` ex.: `ESTUDANTE`; `termo` procura no nome/email; `ativa` = `true`/`false` |
| GET | `/api/usuarios/{id}` | ADMIN | Detalhe de uma conta |
| PATCH | `/api/usuarios/{id}/ativar` | ADMIN | |
| PATCH | `/api/usuarios/{id}/desativar` | ADMIN | Não pode desativar-se a si próprio nem o último admin ativo (422), mesmo com pedidos simultâneos |
| POST | `/api/usuarios/instituicao` | ADMIN | Cria conta da coordenação: `{"nomeCompleto":"...","email":"..."}` → `senhaTemporaria` por email (ou na resposta se o email falhar) |
| POST | `/api/usuarios/admin` | ADMIN | Cria outro administrador (mesmo corpo) |
| POST | `/api/usuarios/{id}/repor-senha` | ADMIN, INSTITUICAO | Nova senha temporária. Alvo ADMIN (só por outro ADMIN): link de redefinição por email, exige o email ligado. INSTITUICAO: estudantes e orientadores da sua instituição |

---

## 9. Cursos — `/api/cursos`

| Método | Rota | Acesso | Corpo |
|---|---|---|---|
| GET | `/api/cursos` | Autenticado | Cursos ativos, por nome |
| POST | `/api/cursos` | ADMIN, INSTITUICAO | `{"nome":"Engenharia Informática","sigla":"EI"}` |
| PUT | `/api/cursos/{id}` | ADMIN, INSTITUICAO | Igual ao POST |
| PATCH | `/api/cursos/{id}/ativar` · `/desativar` | ADMIN, INSTITUICAO | |

Nome repetido na mesma instituição dá 409.

## 10. Orientadores — `/api/orientadores`

| Método | Rota | Acesso | Corpo / notas |
|---|---|---|---|
| POST | `/api/orientadores` | ADMIN, INSTITUICAO | `{"nomeCompleto":"...","email":"...","departamento":"Informática"}` → `senhaTemporaria` |
| GET | `/api/orientadores?termo=` | ADMIN, INSTITUICAO | Paginado; `termo` procura no nome/email |
| PATCH | `/api/orientadores/{id}/ativar` · `/desativar` | ADMIN, INSTITUICAO | |

---

## 11. Estudantes — gestão pela coordenação — `/api/estudantes`

| Método | Rota | Acesso | Corpo / notas |
|---|---|---|---|
| POST | `/api/estudantes` | ADMIN, INSTITUICAO | `{"nomeCompleto":"...","email":"...","numeroEstudante":"INF2026A01","cursoId":1,"anoCurricular":3}` (`cursoId` e `anoCurricular` opcionais; ano entre 1 e 6) → `senhaTemporaria` |
| PUT | `/api/estudantes/{id}` | ADMIN, INSTITUICAO | `{"nomeCompleto":"...","email":"...","cursoId":1,"anoCurricular":4}` |
| GET | `/api/estudantes` | ADMIN, INSTITUICAO | Paginado |
| GET | `/api/estudantes/{id}` | ADMIN, INSTITUICAO | Dados básicos |
| GET | `/api/estudantes/pesquisar?termo=` | ADMIN, INSTITUICAO | Por número ou nome |
| PATCH | `/api/estudantes/{id}/ativar` · `/desativar` | ADMIN, INSTITUICAO | |
| GET | `/api/estudantes/{id}/perfil` | ADMIN, INSTITUICAO, ORIENTADOR | Perfil completo (igual ao `me/perfil`) |
| GET | `/api/estudantes/{id}/cv` | ADMIN, INSTITUICAO, ORIENTADOR | Descarrega o PDF |
| GET | `/api/estudantes/{id}/documentos` | ADMIN, INSTITUICAO, ORIENTADOR | Situação de cada tipo de documento |

A senha inicial do estudante é a **senha temporária** da resposta. O nº de estudante já não serve como senha.

## 12. Estudantes — área do próprio estudante — `/api/estudantes/me`

Todas exigem o papel ESTUDANTE.

| Método | Rota | Corpo / notas |
|---|---|---|
| GET | `/api/estudantes/me/perfil` | Perfil + `completude` (`percentagem` e `emFalta`) + `documentacao` (`podeCandidatar`, `documentosValidados`, listas de em falta, pendentes e rejeitados) |
| PUT | `/api/estudantes/me/perfil` | Ver o exemplo abaixo |
| PUT | `/api/estudantes/me/competencias` | Substitui a lista toda: `{"competencias":[{"nome":"Java","nivel":4},{"nome":"Docker","nivel":2}]}` (nível 1–5, máx. 30) |
| POST | `/api/estudantes/me/cv` | multipart, campo `ficheiro` (PDF ≤ 5 MB). Substitui o anterior |
| GET | `/api/estudantes/me/cv` | Descarrega o PDF |
| DELETE | `/api/estudantes/me/cv` | Apaga o CV (204) |
| GET | `/api/estudantes/me/documentos` | Cada tipo ativo com o estado do documento (`null` se ainda não foi enviado) |
| POST | `/api/estudantes/me/documentos/{tipoId}` | multipart, campo `ficheiro` (PDF ≤ 5 MB). Envia ou substitui |
| DELETE | `/api/estudantes/me/documentos/{tipoId}` | Apaga (204). Não é permitido se já estiver validado |
| GET | `/api/estudantes/me/documentos/{tipoId}/ficheiro` | Descarrega o PDF |

Exemplo do `PUT /me/perfil`:

```json
{
  "resumo": "Gosto de backend com Java.",
  "localizacao": "Luanda",
  "disponibilidade": "HIBRIDO",
  "aceitaDeslocar": true,
  "linkedinUrl": "https://linkedin.com/in/ana",
  "githubUrl": "https://github.com/ana",
  "idiomas": [
    { "idioma": "Português", "nivel": "NATIVO" },
    { "idioma": "Inglês", "nivel": "INTERMEDIO" }
  ]
}
```

Regras do perfil e dos ficheiros:
- `disponibilidade`: `PRESENCIAL`, `REMOTO` ou `HIBRIDO`.
- `nivel` dos idiomas: `BASICO`, `INTERMEDIO`, `AVANCADO` ou `NATIVO` (máx. 10 idiomas).
- Os links têm de começar por `https://`.
- O PUT substitui tudo: omitir `idiomas` apaga os idiomas.
- Curso, ano, nome e email são geridos pela coordenação, não pelo estudante.
- Competências que só diferem em acentos ou maiúsculas contam como repetidas (422).
- Ficheiros: só PDF verdadeiro. Um ficheiro renomeado para `.pdf` dá 422.
- Um documento **validado** não pode ser substituído nem apagado.

Envio de ficheiros com curl:

```bash
curl -s -X POST $API/estudantes/me/cv -H "Authorization: Bearer $TOKEN" \
  -F "ficheiro=@/caminho/cv.pdf;type=application/pdf"

curl -s -X POST $API/estudantes/me/documentos/1 -H "Authorization: Bearer $TOKEN" \
  -F "ficheiro=@/caminho/declaracao.pdf;type=application/pdf"

# Descarregar para um ficheiro
curl -s $API/estudantes/me/cv -H "Authorization: Bearer $TOKEN" -o meu-cv.pdf
```

### Completude do perfil (9 itens, mesmo peso)

Curso · Ano curricular · Resumo · Localização · Disponibilidade · Pelo menos 3 competências · Pelo menos 1 idioma · CV · Documentos obrigatórios entregues.

## 13. Competências — `/api/competencias`

| Método | Rota | Acesso | Notas |
|---|---|---|---|
| GET | `/api/competencias?termo=spr` | Autenticado | Autocompletar do catálogo (máx. 20). Não distingue acentos nem maiúsculas |

---

## 14. Tipos de documento — `/api/tipos-documento`

| Método | Rota | Acesso | Corpo / notas |
|---|---|---|---|
| GET | `/api/tipos-documento` | Autenticado | O ESTUDANTE vê só os ativos; a coordenação vê todos |
| POST | `/api/tipos-documento` | ADMIN, INSTITUICAO | `{"nome":"Declaração de frequência","descricao":"...","obrigatorio":true,"visivelParaEmpresa":true}` (`visivelParaEmpresa`: a empresa vê estes documentos dos seus candidatos; omitido = `false`) |
| PUT | `/api/tipos-documento/{id}` | ADMIN, INSTITUICAO | Igual ao POST (`visivelParaEmpresa` omitido mantém o valor) |
| PATCH | `/api/tipos-documento/{id}/ativar` · `/desativar` | ADMIN, INSTITUICAO | Um tipo desativado deixa de contar para as regras |

## 15. Validação de documentos — `/api/documentos`

| Método | Rota | Acesso | Corpo / notas |
|---|---|---|---|
| GET | `/api/documentos/pendentes?tipoId=` | ADMIN, INSTITUICAO | Fila paginada, mais antigos primeiro. Cada item traz `ficheiroId` |
| GET | `/api/documentos/{id}/ficheiro` | ADMIN, INSTITUICAO, ORIENTADOR | Descarrega o PDF |
| POST | `/api/documentos/validar` | ADMIN, INSTITUICAO | `{"documentos":[{"id":1,"ficheiroId":10},{"id":2,"ficheiroId":11}]}` (máx. 100) |
| POST | `/api/documentos/{id}/rejeitar` | ADMIN, INSTITUICAO | `{"motivo":"Documento ilegível, envie outra vez.","ficheiroId":10}` (motivo com 10 a 500 caracteres) |

- **`ficheiroId` é obrigatório.** É o ficheiro que a coordenação abriu. Se o estudante o substituiu entretanto, o documento é ignorado no lote, ou a rejeição dá 422, com a mensagem "O documento foi substituído entretanto. Abra-o novamente."
- A resposta da validação em lote é `{"validados": N, "ignorados": [{"id":..., "motivo":"..."}]}`. Os motivos são "Documento não encontrado.", "O documento já está validado." e "O documento está rejeitado.".
- Rejeitar um documento **já validado** é permitido: é assim que a coordenação o reabre, para o estudante o poder corrigir.

### Regras documentais (usadas nas próximas fases)

| Situação | Pode candidatar-se | Documentos validados |
|---|---|---|
| Falta algum obrigatório | ❌ | ❌ |
| Algum obrigatório rejeitado | ❌ | ❌ |
| Obrigatórios entregues, algum pendente | ✅ | ❌ |
| Todos os obrigatórios validados | ✅ | ✅ |

---

## 16. Empresas — `/api/empresas`

| Método | Rota | Acesso | Corpo / notas |
|---|---|---|---|
| POST | `/api/empresas` | **Público** | `{"nome":"Tech Angola","nif":"5417000001","emailContacto":"rh@tech.ao","telefone":"...","endereco":"...","setorAtividade":"TI","descricao":"..."}`. NIF: 10 dígitos ou formato de BI. Fica `PENDENTE` |
| GET | `/api/empresas` | ADMIN, INSTITUICAO | Paginado |
| GET | `/api/empresas/pesquisar?termo=` | ADMIN, INSTITUICAO | Por nome ou NIF |
| GET | `/api/empresas/estado/{estado}` | ADMIN, INSTITUICAO | `PENDENTE`, `APROVADA` ou `REJEITADA` |
| GET | `/api/empresas/{id}` | ADMIN, INSTITUICAO | |
| PUT | `/api/empresas/{id}` | ADMIN, INSTITUICAO | `{"nome","emailContacto","telefone","endereco","setorAtividade","descricao"}` |
| POST | `/api/empresas/{id}/aprovar` | ADMIN | Devolve `linkAtivacao` com o `token` do convite (válido 48 h) |
| POST | `/api/empresas/{id}/reenviar-convite` | ADMIN | Novo link; o anterior deixa de valer |
| POST | `/api/empresas/ativar-conta` | **Público** | `{"token":"<do link>","definirSenha":"..."}` → 204 |
| PATCH | `/api/empresas/{id}/rejeitar` | ADMIN | Só para pendentes |
| PATCH | `/api/empresas/{id}/ativar` · `/desativar` | ADMIN, INSTITUICAO | |

Fluxo: **registo → aprovar → copiar o `token` do `linkAtivacao` → ativar-conta → login com `emailContacto` + senha definida.**

Fase 6: o link de convite vai por email à empresa; só aparece na resposta da aprovação se o email estiver desligado ou falhar (`credenciaisEnviadas: false`).

## 17. Supervisores (área da empresa) — `/api/empresas/me/supervisores`

Todas exigem o papel EMPRESA. Cada empresa só vê os seus supervisores (os de outra empresa dão 404).

| Método | Rota | Corpo / notas |
|---|---|---|
| POST | `/api/empresas/me/supervisores` | `{"nomeCompleto":"...","email":"...","cargo":"Engenheiro","telefone":"..."}` → `senhaTemporaria` |
| GET | `/api/empresas/me/supervisores` | Paginado |
| PATCH | `/api/empresas/me/supervisores/{id}/ativar` · `/desativar` | |
| POST | `/api/empresas/me/supervisores/{id}/repor-senha` | Nova senha temporária |

## 18. Vagas — `/api/vagas`

| Método | Rota | Acesso | Corpo / notas |
|---|---|---|---|
| POST | `/api/vagas` | EMPRESA | `{"titulo":"Estágio Backend","descricao":"...","requisitos":"...","areaFormacao":"Eng. Informática","modalidade":"HIBRIDO","localizacao":"Luanda","numeroVagas":2,"dataLimiteCandidatura":"2026-12-31"}`. Fica `RASCUNHO` |
| PATCH | `/api/vagas/{id}/publicar` | EMPRESA | Só rascunhos com data-limite futura |
| PATCH | `/api/vagas/{id}/encerrar` | EMPRESA | Só vagas publicadas |
| GET | `/api/vagas/minhas` | EMPRESA | Todas as vagas da empresa |
| GET | `/api/vagas` | ESTUDANTE, EMPRESA, INSTITUICAO, ADMIN | Só as publicadas de empresas aprovadas e ativas |
| GET | `/api/vagas/{id}` | ESTUDANTE, EMPRESA, INSTITUICAO, ADMIN | Só se estiver publicada. Inclui `competencias` e `cursosAlvo` |
| PUT | `/api/vagas/{id}/competencias` | EMPRESA (dona) | `{"competencias":[{"competenciaId":7,"obrigatoria":true,"nivelMinimo":3}]}` (ids de `GET /api/competencias`; máx. 30; vazia apaga) |
| PUT | `/api/vagas/{id}/cursos-alvo` | EMPRESA (dona) | `{"cursoIds":[1,4]}` (cursos ativos; vazia apaga) |

- `modalidade`: `PRESENCIAL`, `REMOTO` ou `HIBRIDO`.
- Uma empresa só gere as suas vagas (403 nas de outra).

---

## 19. Candidaturas — `/api/candidaturas`

Percurso: **SUBMETIDA → EM_ENTREVISTA → APROVADA (com prazo) → CONFIRMADA**. A aprovação não é o estágio: o estágio é criado na Fase 4 a partir da candidatura confirmada. Detalhe completo em [`docs/api/candidaturas.md`](docs/api/candidaturas.md).

| Método | Rota | Acesso | Corpo / notas |
|---|---|---|---|
| POST | `/api/vagas/{vagaId}/candidaturas` | ESTUDANTE | `{"mensagem":"..."}` (opcional). Exige vaga aberta, documentação a permitir e menos de 5 ativas |
| GET | `/api/candidaturas/minhas?estado=` | ESTUDANTE | Inclui a entrevista e o `prazoResposta` |
| POST | `/api/candidaturas/{id}/confirmar` · `/recusar` · `/desistir` | ESTUDANTE | Confirmar retira as outras candidaturas; depois do prazo dá 422 |
| GET | `/api/candidaturas/empresa?vagaId=&estado=&ordenar=` | EMPRESA | Candidaturas às suas vagas; `ordenar=compatibilidade` = mais compatíveis primeiro |
| PUT | `/api/candidaturas/{id}/entrevista` | EMPRESA | `{"dataHora":"2026-11-05T10:00:00+01:00","formato":"PRESENCIAL","local":"Sede"}` ou `"formato":"ONLINE","link":"https://..."` |
| POST | `/api/candidaturas/{id}/nao-selecionar` · `/reprovar` | EMPRESA | `{"observacoes":"..."}` (internas, o estudante não vê) |
| POST | `/api/candidaturas/{id}/aprovar` | EMPRESA | `{"prazoResposta":"2026-11-02","observacoes":"..."}` (prazo: hoje a 30 dias; por omissão 5) |
| GET | `/api/candidaturas/{id}/candidato` · `/candidato/cv` | EMPRESA | Perfil e CV do candidato |
| GET | `/api/candidaturas/{id}/candidato/documentos` | EMPRESA | Documentos dos tipos visíveis para a empresa (com estado) |
| GET | `/api/candidaturas/{id}/candidato/documentos/{documentoId}/ficheiro` | EMPRESA | O PDF |
| GET | `/api/candidaturas?estado=&vagaId=&estudanteId=` | ADMIN, INSTITUICAO, ORIENTADOR | Todas as candidaturas da instituição |
| GET | `/api/candidaturas/{id}` · `/{id}/historico` · `/{id}/compatibilidade` | dono, empresa da vaga, coordenação | Detalhe, histórico e detalhe da compatibilidade |

Automático: confirmar → as outras candidaturas ficam `RETIRADA`; vaga cheia ou encerrada → as restantes ficam `ENCERRADA`; prazo ultrapassado → `EXPIRADA` (verificado de hora a hora e no momento da confirmação).

## 19-A. Compatibilidade, recomendações e IA (Fase 3)

Precisa do serviço Python `../gestao-estagios-ia` ligado e da mesma `IA_CHAVE_SERVICO` nos dois `.env`.
Sem ele, tudo responde, mas a compatibilidade fica `A_CALCULAR`. Detalhe em [docs/api/ia.md](docs/api/ia.md).

| Método | Rota | Acesso | Notas |
|---|---|---|---|
| GET | `/api/vagas/recomendadas?page=0&size=10` | ESTUDANTE | `{estado: PRONTO \| A_CALCULAR \| JA_CONFIRMOU, itens: [{vaga, compatibilidade}], pagina, tamanho, total}` |
| GET | `/api/vagas/{id}/compatibilidade` | ESTUDANTE | `{estado, compatibilidade (0–100), componentes: [SEMANTICA, COMPETENCIAS, ACADEMICO, PREFERENCIAS], calculadoEm}` |
| GET | `/api/candidaturas/{id}/compatibilidade` | dono, empresa da vaga, coordenação | Igual; explicações na 3.ª pessoa para a empresa |
| GET | `/api/ia/estado` | ADMIN, INSTITUICAO | `{ligada, servico: DISPONIVEL \| INDISPONIVEL \| DESLIGADO, modelo, vetores: {PENDENTE, ATUALIZADO, SEM_TEXTO, ERRO}}` |
| POST | `/api/ia/recalcular` | ADMIN | 202 `{marcados}`: recalcula todos os vetores |

Para testar: preencher o perfil, competências e CV do estudante; criar a vaga com competências; esperar que
`GET /api/ia/estado` mostre `PENDENTE: 0` (segundos); depois `GET /api/vagas/recomendadas`.
Teste automático: `bash scripts/e2e-fase3.sh`.

## 19-B. Notificações (Fase 6) — `/api/notificacoes`

| Método | Rota | Acesso | Notas |
|---|---|---|---|
| GET | `/api/notificacoes?apenasNaoLidas=&page=&size=` | Qualquer papel | Os avisos de quem pede; `size` até 50 |
| GET | `/api/notificacoes/contagem` | Qualquer papel | `{ "naoLidas": n }` |
| PATCH | `/api/notificacoes/{id}/lida` · `/api/notificacoes/lidas` | Qualquer papel | 204; aviso de outra pessoa → 404 |
| GET | `/api/notificacoes/stream` | Qualquer papel | SSE: `contagem`, `notificacao`, `ping` (token no cabeçalho) |

Detalhe em [docs/api/notificacoes.md](docs/api/notificacoes.md).

## 19-C. Área do ADMIN — painel e segurança

| Método | Rota | Acesso | Notas |
|---|---|---|---|
| GET | `/api/painel/admin` | ADMIN | Empresas, contas, acessos (24 h e 7 dias), email e IA numa chamada |
| GET | `/api/painel/admin/emails-falhados` | ADMIN | Emails de aviso falhados nos últimos 7 dias |
| GET | `/api/seguranca/bloqueios` | ADMIN | Bloqueios por falhas de login em curso |

Detalhe em [docs/api/painel-admin.md](docs/api/painel-admin.md) e [docs/api/seguranca.md](docs/api/seguranca.md).

## 20. Outros

| Método | Rota | Acesso | Notas |
|---|---|---|---|
| GET | `/actuator/health` | Público | `{"status":"UP"}` |

## 21. Dicas para testar

- **Postman / Insomnia:** cria uma variável `token` por papel (admin, coord, estudante, empresa…) para alternar entre utilizadores sem refazer o login.
- **Ficheiros grandes:** um PDF acima de 5 MB deve devolver 413 com "O ficheiro excede o limite de 5 MB.".
- **Ficheiros enviados** ficam em `./storage` (configurável com `STORAGE_DIR`), fora do git.
- **Base limpa:** o `scripts/e2e-fase1.sh` usa sempre uma base temporária própria e não toca na tua base de desenvolvimento.
