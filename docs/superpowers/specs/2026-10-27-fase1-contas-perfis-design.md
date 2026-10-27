# Fase 1 — Contas e perfis

Data: 2026-10-27 · Estado: aprovado em conversa, aguarda revisão desta especificação

## Objetivo

Dar a cada papel a sua conta e o seu perfil, e preparar o perfil do estudante
com dados estruturados para o módulo de IA (Fase 3) e para as métricas (Fase 7).

Contexto de domínio já decidido:

- O estágio é acompanhado por um **SUPERVISOR** (funcionário da empresa) e por um
  **ORIENTADOR** académico (docente do INSUTEC).
- Na Fase 5 a nota base será calculada automaticamente; o orientador valida e
  dá o parecer. Nada disso entra nesta fase.
- Não há servidor de email: senhas temporárias voltam na resposta da API até à Fase 6.
- Documentos do estudante: na Fase 1 quem valida é a coordenação; o modelo fica
  preparado para uma verificação automática por IA numa fase posterior (secção 4).

## Fora do âmbito

Candidaturas, IA (incluindo a verificação automática de documentos), estágios,
avaliações, envio de email, competências nas vagas (entram na Fase 3, reutilizando
o catálogo criado aqui), emissão de declarações pelo próprio sistema.

## 1. Papéis e criação de contas

| Papel | Quem é | Criado por | Ligação |
|---|---|---|---|
| ADMIN | Administrador | Arranque | — |
| INSTITUICAO | Coordenação de estágios | ADMIN | `usuario.instituicao_id` |
| ORIENTADOR (novo) | Docente | INSTITUICAO ou ADMIN | `usuario.instituicao_id` + tabela `orientador` |
| SUPERVISOR | Funcionário da empresa | EMPRESA (a própria) | tabela `supervisor.empresa_id` |
| ESTUDANTE | Estudante | INSTITUICAO ou ADMIN | `estudante.instituicao_id` |

Regras comuns a todas as contas criadas por outra pessoa (INSTITUICAO, ORIENTADOR,
SUPERVISOR, ESTUDANTE):

- O sistema gera uma **senha temporária aleatória** de 12 caracteres
  (`SecureRandom`, letras e dígitos sem caracteres ambíguos `0 O o 1 l I`).
- A senha aparece **uma única vez**, no campo `senhaTemporaria` da resposta de criação.
- A conta fica com `alteracaoSenhaObrigatoria = true` (o fluxo atual de troca no
  1º acesso mantém-se).
- O email é normalizado (trim + minúsculas) e tem de ser único em `usuario`.
- A instituição é a do utilizador que cria (INSTITUICAO); se quem cria é ADMIN,
  usa-se o INSUTEC (sigla `INSUTEC`). O sistema continua a assumir uma só
  instituição, mas a coluna fica pronta para várias.

**Mudança de comportamento:** o registo de estudantes deixa de usar o número de
estudante como senha inicial e passa a usar a senha temporária aleatória.

**Repor senha** (para quem perdeu a senha temporária antes da Fase 6): gera nova
senha temporária e volta a exigir a troca.

- ADMIN pode repor de qualquer conta que não seja ADMIN.
- INSTITUICAO pode repor de ESTUDANTE e ORIENTADOR da sua instituição.
- EMPRESA pode repor dos seus SUPERVISORES.

## 2. Modelo de dados (migration `V9__contas_e_perfis.sql`)

```
papeis                + linha ('ORIENTADOR', 'Docente que orienta estágios')

curso                 id, instituicao_id FK, nome varchar(150), sigla varchar(20) null,
                      ativo bool default true, criado_em, atualizado_em
                      UNIQUE (instituicao_id, nome)

estudante  (+colunas) curso_id FK null, ano_curricular smallint null CHECK 1..6,
                      resumo text null, localizacao varchar(180) null,
                      disponibilidade varchar(20) null CHECK IN (PRESENCIAL, REMOTO, HIBRIDO),
                      linkedin_url varchar(255) null, github_url varchar(255) null,
                      cv_ficheiro_id FK ficheiro null

estudante_idioma      estudante_id FK, idioma varchar(60), nivel varchar(20)
                      CHECK IN (BASICO, INTERMEDIO, AVANCADO, NATIVO)
                      PK (estudante_id, idioma)

competencia           id, nome varchar(80), nome_normalizado varchar(80) UNIQUE, criado_em

estudante_competencia estudante_id FK, competencia_id FK, nivel smallint CHECK 1..5
                      PK (estudante_id, competencia_id)

ficheiro              id, nome_original varchar(255), tipo_conteudo varchar(100),
                      tamanho_bytes bigint, hash_sha256 char(64),
                      caminho_relativo varchar(500), dono_usuario_id FK, criado_em

orientador            usuario_id PK/FK, departamento varchar(120) null

supervisor            usuario_id PK/FK, empresa_id FK not null, cargo varchar(120) null,
                      telefone varchar(30) null

tipo_documento        id, instituicao_id FK, nome varchar(120), descricao varchar(500) null,
                      obrigatorio bool, permite_validacao_automatica bool default false,
                      ativo bool default true, criado_em, atualizado_em
                      UNIQUE (instituicao_id, nome)

documento_estudante   id, estudante_id FK, tipo_documento_id FK, ficheiro_id FK,
                      estado varchar(20) CHECK IN (PENDENTE, VALIDADO, REJEITADO),
                      submetido_em,
                      motivo_rejeicao varchar(500) null,
                      validado_por_usuario_id FK null, validado_em null,
                      origem_validacao varchar(20) null CHECK IN (MANUAL, AUTOMATICA),
                      -- preenchidos só quando existir a verificação por IA:
                      verificacao_auto_resultado varchar(20) null
                          CHECK IN (CONFORME, SUSPEITO, INCONCLUSIVO),
                      verificacao_auto_confianca numeric(5,4) null,
                      verificacao_auto_detalhes jsonb null,
                      verificacao_auto_em null
                      UNIQUE (estudante_id, tipo_documento_id)
```

A entidade `Usuario` passa a mapear `instituicao_id` (`@ManyToOne` LAZY, opcional).

## 3. Regras do perfil do estudante

- **Dados académicos** (curso, ano curricular, nome, email) são da
  responsabilidade da INSTITUICAO/ADMIN. O estudante não os altera.
- **Dados pessoais/profissionais** (resumo, localização, disponibilidade, links,
  idiomas, competências, CV) são editados pelo próprio estudante.
- **Curso:** tem de existir, estar ativo e ser da mesma instituição do estudante.
- **Links:** opcionais; se presentes, têm de começar por `https://`.
- **Idiomas:** no máximo 10; idioma não repetido (comparação sem maiúsculas).
- **Competências:** no máximo 30 por estudante; o `PUT` substitui a lista toda.
  - Normalização da chave: trim, espaços múltiplos → um, minúsculas, sem acentos
    (`"  Spring   Boot "` e `"spring boot"` → `spring boot`).
  - Se a chave não existe no catálogo, cria-se com o nome escrito pelo estudante
    (sem espaços extra). Se existe, reutiliza-se.
  - Nome repetido no mesmo pedido → 422.
- **CV:**
  - Apenas PDF: `Content-Type` `application/pdf` **e** ficheiro a começar por `%PDF-`.
  - Máximo 5 MB (`spring.servlet.multipart.max-file-size: 5MB`). Acima disso → 413 com mensagem.
  - Guardado em `${app.storage.dir}/cv/<ano>/<uuid>.pdf` (por omissão `./storage`, fora do git).
  - Novo CV substitui o anterior; o ficheiro antigo é apagado do disco **depois do commit**.
  - Leitura: o próprio estudante, INSTITUICAO, ADMIN e ORIENTADOR.
- **Completude do perfil (%)**: 9 itens com o mesmo peso:
  curso, ano curricular, resumo, localização, disponibilidade, ≥ 3 competências,
  ≥ 1 idioma, CV, documentos obrigatórios entregues.
  `percentagem = round(preenchidos / 9 × 100)`. Se não existir nenhum tipo de
  documento obrigatório ativo, o último item conta como cumprido.
  A resposta inclui também a lista dos itens em falta.

## 4. Documentos do estudante

### Tipos de documento
- Criados e geridos pela INSTITUICAO/ADMIN (ex.: "Declaração de frequência",
  "Declaração com notas"). Cada tipo é **obrigatório** ou **opcional**.
- Desativar um tipo esconde-o dos estudantes e deixa de contar para as regras;
  os documentos já enviados mantêm-se.
- `permite_validacao_automatica` existe já, mas fica `false` e sem efeito até
  existir a verificação por IA.

### Envio pelo estudante
- Formato: **só PDF** nesta fase (`application/pdf` e conteúdo a começar por
  `%PDF-`), igual ao CV. Máximo 5 MB. Imagens (JPEG/PNG) podem ser aceites mais tarde.
- Um documento por tipo. Reenviar substitui o anterior, volta a `PENDENTE` e limpa
  a validação; o ficheiro antigo é apagado do disco depois do commit.
- Um documento `VALIDADO` **não** pode ser substituído nem apagado pelo estudante
  (evita trocar o ficheiro depois de validado). Para o corrigir, a coordenação
  rejeita-o primeiro.
- Guardado em `${app.storage.dir}/documentos/<ano>/<uuid>.pdf`.

### Validação pela coordenação (INSTITUICAO, ADMIN)
- **Fila de pendentes:** ordenada pelo envio mais antigo, com filtro por tipo.
  Na Fase 2 passa a mostrar primeiro os estudantes com candidatura aceite.
- **Validação em lote:** recebe uma lista de IDs e valida os que estão `PENDENTE`.
  A resposta indica quantos foram validados e quais foram ignorados (e porquê).
- **Rejeição:** um a um, com motivo obrigatório (10 a 500 caracteres). O estudante
  vê o motivo e pode reenviar.
- Cada validação ou rejeição regista quem, quando e `origem_validacao = MANUAL`.

### Situação documental (usada pelas fases seguintes)
`DocumentacaoService.situacao(estudanteId)` devolve:
- `podeCandidatar`: todos os tipos obrigatórios ativos estão entregues e nenhum
  está `REJEITADO`. A Fase 2 bloqueia a candidatura se for `false`.
- `documentosValidados`: todos os obrigatórios ativos estão `VALIDADO`.
  A Fase 4 bloqueia o início do estágio se for `false`.
- A lista de obrigatórios em falta, pendentes e rejeitados.

A situação aparece também no perfil do estudante.

### Preparação para a IA (não implementado nesta fase)
Mais tarde, o serviço Python pré-verifica cada documento enviado (OCR + presença
do nome/nº de estudante, tipo e data) e preenche os campos `verificacao_auto_*`.
Nos tipos com `permite_validacao_automatica = true`, os casos `CONFORME` de alta
confiança são validados com `origem_validacao = AUTOMATICA`. Os restantes casos, e
todas as rejeições, continuam com a coordenação, que pode rever por amostragem.

## 5. Endpoints

Todos exigem JWT válido e senha já trocada (regra atual do `SecurityConfig`).

### Comuns
| Método | Rota | Quem | Descrição |
|---|---|---|---|
| GET | `/api/me` | qualquer | Utilizador + papéis + instituição + perfil do papel (estudante, orientador, supervisor ou empresa) |
| GET | `/api/competencias?termo=` | qualquer | Autocompletar do catálogo (máx. 20) |
| GET | `/api/cursos` | qualquer | Cursos ativos da instituição |

### Administração
| Método | Rota | Quem |
|---|---|---|
| POST | `/api/usuarios/instituicao` | ADMIN — cria conta INSTITUICAO |
| POST | `/api/usuarios/{id}/repor-senha` | ADMIN, INSTITUICAO (regras da secção 1) |
| POST | `/api/cursos` | INSTITUICAO, ADMIN |
| PUT | `/api/cursos/{id}` | INSTITUICAO, ADMIN |
| PATCH | `/api/cursos/{id}/ativar` · `/desativar` | INSTITUICAO, ADMIN |
| POST · GET | `/api/orientadores` | INSTITUICAO, ADMIN (GET paginado, pesquisa por `termo`) |
| PATCH | `/api/orientadores/{id}/ativar` · `/desativar` | INSTITUICAO, ADMIN |

### Estudantes
| Método | Rota | Quem |
|---|---|---|
| POST | `/api/estudantes` | INSTITUICAO, ADMIN — passa a aceitar `cursoId` e `anoCurricular` opcionais e devolve `senhaTemporaria` |
| PUT | `/api/estudantes/{id}` | INSTITUICAO, ADMIN — nome, email, curso, ano |
| GET | `/api/estudantes/{id}/perfil` | INSTITUICAO, ADMIN, ORIENTADOR |
| GET | `/api/estudantes/{id}/cv` | INSTITUICAO, ADMIN, ORIENTADOR |
| GET · PUT | `/api/estudantes/me/perfil` | ESTUDANTE |
| PUT | `/api/estudantes/me/competencias` | ESTUDANTE |
| POST · GET · DELETE | `/api/estudantes/me/cv` | ESTUDANTE (POST multipart, campo `ficheiro`) |

### Empresa → supervisores
| Método | Rota | Quem |
|---|---|---|
| POST · GET | `/api/empresas/me/supervisores` | EMPRESA |
| PATCH | `/api/empresas/me/supervisores/{id}/ativar` · `/desativar` | EMPRESA |
| POST | `/api/empresas/me/supervisores/{id}/repor-senha` | EMPRESA |

Uma empresa só vê e gere os seus supervisores; tentar outro → 404
(não revelar que existe).

### Documentos
| Método | Rota | Quem |
|---|---|---|
| GET | `/api/tipos-documento` | qualquer (ESTUDANTE vê só os ativos) |
| POST · PUT | `/api/tipos-documento` · `/{id}` | INSTITUICAO, ADMIN |
| PATCH | `/api/tipos-documento/{id}/ativar` · `/desativar` | INSTITUICAO, ADMIN |
| GET | `/api/estudantes/me/documentos` | ESTUDANTE — cada tipo ativo com o estado do seu documento |
| POST · DELETE | `/api/estudantes/me/documentos/{tipoId}` | ESTUDANTE (POST multipart, campo `ficheiro`) |
| GET | `/api/estudantes/me/documentos/{tipoId}/ficheiro` | ESTUDANTE |
| GET | `/api/estudantes/{id}/documentos` | INSTITUICAO, ADMIN, ORIENTADOR |
| GET | `/api/documentos/pendentes?tipoId=` | INSTITUICAO, ADMIN (paginado) |
| GET | `/api/documentos/{id}/ficheiro` | INSTITUICAO, ADMIN, ORIENTADOR |
| POST | `/api/documentos/validar` | INSTITUICAO, ADMIN — corpo `{ "ids": [...] }` |
| POST | `/api/documentos/{id}/rejeitar` | INSTITUICAO, ADMIN — corpo `{ "motivo": "..." }` |

## 6. Organização do código

Segue a estrutura por módulo já usada (`controller/dto/entity/repository/service`).

- `shared/seguranca/UsuarioAtual` — obtém o ID do utilizador a partir do JWT
  (substitui o parsing repetido no `EmpresaService`/`VagaService`).
- `shared/seguranca/GeradorSenhaTemporaria`
- `shared/armazenamento/ArmazenamentoFicheiros` — guardar/ler/apagar no disco +
  entidade `Ficheiro`. Será reutilizado nos documentos da Fase 5.
- `empresas/service/EmpresaAtual` — resolve a empresa do utilizador autenticado
  (o `VagaService` passa a usá-lo).
- Novos módulos: `cursos`, `competencias`, `orientadores`, `supervisores`,
  `documentos`, `perfil` (`/api/me`).
- `ContaService` (em `identity`) — criação de contas com senha temporária e repor
  senha; usado por estudantes, orientadores, supervisores e INSTITUICAO.

## 7. Erros

Usa o `ErroApiHandler` atual: 400 validação, 403 sem permissão, 404 não existe ou
não é teu, 409 duplicado (email, curso), 422 regra de negócio, 413 ficheiro grande
(handler novo para `MaxUploadSizeExceededException`).

## 8. Testes

- Unitários (Mockito): normalização de competências, completude do perfil,
  validação do PDF (CV e documentos), gerador de senha, regras de quem pode repor
  senha de quem, isolamento empresa ↔ supervisores, situação documental
  (`podeCandidatar` / `documentosValidados`), substituição bloqueada de documento
  validado, validação em lote com IDs mistos.
- Percurso completo numa base temporária `gestao_estagios_e2e`, apagada no fim:
  ADMIN cria INSTITUICAO → INSTITUICAO cria curso, orientador e estudante →
  estudante troca a senha, preenche o perfil, competências e CV →
  coordenação cria tipos de documento → estudante envia os documentos →
  coordenação rejeita um e valida os outros em lote → estudante reenvia →
  coordenação valida → completude 100% e `documentosValidados = true` →
  orientador descarrega o CV → empresa cria supervisor → supervisor entra.
