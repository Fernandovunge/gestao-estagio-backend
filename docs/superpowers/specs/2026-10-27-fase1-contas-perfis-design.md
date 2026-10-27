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

## Fora do âmbito

Candidaturas, IA, estágios, avaliações, envio de email, competências nas vagas
(entram na Fase 3, reutilizando o catálogo criado aqui).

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
- **Completude do perfil (%)**: 8 itens com o mesmo peso:
  curso, ano curricular, resumo, localização, disponibilidade, ≥ 3 competências,
  ≥ 1 idioma, CV. `percentagem = round(preenchidos / 8 × 100)`.
  A resposta inclui também a lista dos itens em falta.

## 4. Endpoints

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

## 5. Organização do código

Segue a estrutura por módulo já usada (`controller/dto/entity/repository/service`).

- `shared/seguranca/UsuarioAtual` — obtém o ID do utilizador a partir do JWT
  (substitui o parsing repetido no `EmpresaService`/`VagaService`).
- `shared/seguranca/GeradorSenhaTemporaria`
- `shared/armazenamento/ArmazenamentoFicheiros` — guardar/ler/apagar no disco +
  entidade `Ficheiro`. Será reutilizado nos documentos da Fase 5.
- `empresas/service/EmpresaAtual` — resolve a empresa do utilizador autenticado
  (o `VagaService` passa a usá-lo).
- Novos módulos: `cursos`, `competencias`, `orientadores`, `supervisores`, `perfil` (`/api/me`).
- `ContaService` (em `identity`) — criação de contas com senha temporária e repor
  senha; usado por estudantes, orientadores, supervisores e INSTITUICAO.

## 6. Erros

Usa o `ErroApiHandler` atual: 400 validação, 403 sem permissão, 404 não existe ou
não é teu, 409 duplicado (email, curso), 422 regra de negócio, 413 ficheiro grande
(handler novo para `MaxUploadSizeExceededException`).

## 7. Testes

- Unitários (Mockito): normalização de competências, completude do perfil,
  validação do PDF, gerador de senha, regras de quem pode repor senha de quem,
  isolamento empresa ↔ supervisores.
- Percurso completo numa base temporária `gestao_estagios_e2e`, apagada no fim:
  ADMIN cria INSTITUICAO → INSTITUICAO cria curso, orientador e estudante →
  estudante troca a senha, preenche o perfil, competências e CV → completude 100% →
  orientador descarrega o CV → empresa cria supervisor → supervisor entra.
