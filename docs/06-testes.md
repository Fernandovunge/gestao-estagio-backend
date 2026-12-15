# 6. Testes

Há três formas de testar, da mais rápida à mais completa:

| Tipo | Comando | O que prova | Precisa de base de dados? |
|---|---|---|---|
| Testes unitários | `./mvnw test` | As regras de negócio de cada serviço | Cada teste que arranca o Spring cria e apaga a sua própria base temporária (nunca toca na de desenvolvimento) |
| Verificação do esquema | `bash scripts/verificar-esquema.sh` | As migrations aplicam numa base vazia e as entidades batem com o esquema | Cria e apaga uma base temporária |
| Percurso completo (e2e) | `bash scripts/e2e-fase1.sh` · `e2e-fase2.sh` · `e2e-fase3.sh` · `e2e-fase4.sh` · `e2e-fase5a.sh` · `e2e-fase5b.sh` · `e2e-fase3a.sh` · `e2e-externo.sh` · `e2e-supervisor.sh` · `e2e-coordenacao-c.sh` · `e2e-seguranca.sh` · `e2e-plano.sh` · `e2e-dados.sh` | A API inteira funciona de ponta a ponta, como um cliente real | Cria e apaga uma base temporária |
| Serviço de IA (Python) | `cd ../gestao-estagios-ia && pytest -q` (e `pytest -q -m lento` com o modelo verdadeiro) | Rotas, chave, limites, blocos e extração do CV | Nenhuma |
| Manual | Postman / curl | O que quiser verificar à mão | A base de desenvolvimento |

## 6.1 Testes unitários

```bash
./mvnw test
```

Resultado esperado (estado atual): **606 testes, 0 falhas**.

| Classe de teste | O que verifica |
|---|---|
| `AutenticacaoServiceTest` | Login por nº de estudante em maiúsculas e por email (normalizado para minúsculas) |
| `ContaServiceTest` | Criação de contas (email normalizado, senha codificada, email duplicado) e quem pode repor a senha de quem |
| `GestaoContasServiceTest` | Desativar contas, o admin não se desativa, o último admin ativo não é desativado, filtros da lista |
| `PapelServiceTest` | Mensagens claras quando o nome ou o filtro do papel vêm vazios |
| `GeradorSenhaTemporariaTest` | 12 caracteres do alfabeto permitido; duas senhas seguidas são diferentes |
| `CursoServiceTest` | Nome único por instituição, curso inativo ou de outra instituição, lista só com ativos |
| `OrientadorServiceTest` | Criação na instituição do autor, ativar/desativar e listar só na própria instituição |
| `SupervisorServiceTest` | Ligação à empresa do autor, isolamento entre empresas (404), repor senha exige nova troca |
| `EstudanteServiceTest` | Registo com senha temporária (e não o nº), curso/ano, curso inativo, email duplicado na edição |
| `PerfilEstudanteServiceTest` | Substituição de idiomas, idioma repetido, link sem `https://`, o estudante não altera curso/ano |
| `EstudanteCompetenciaServiceTest` | Guardar com nível, atualizar sem recriar, repetidas por acentos, máximo de 30, lista vazia |
| `CalculadoraCompletudeTest` | 0 %, 100 %, 5/9 = 56 %, menos de 3 competências, resumo só com espaços, sem tipos obrigatórios |
| `CvServiceTest` | Novo CV apaga o anterior, primeiro CV, descarregar sem CV |
| `CompetenciaServiceTest`, `NormalizadorCompetenciaTest` | Reutilizar ou criar no catálogo; normalização de espaços, maiúsculas e acentos |
| `TipoDocumentoServiceTest` | Estudante só vê os tipos ativos, coordenação vê todos, nome repetido |
| `DocumentoEstudanteServiceTest` | Envio, reenvio de rejeitado, bloqueio de validado (enviar/apagar), tipo inativo, lista por tipo |
| `ValidacaoDocumentoServiceTest` | Lote com IDs mistos, ficheiro substituído, outra instituição, rejeitar pendente e validado |
| `DocumentacaoServiceTest` | `podeCandidatar` / `documentosValidados` em todos os cenários (falta, pendente, rejeitado, opcional, tipo desativado) |
| `EmpresaServiceTest`, `EmpresaAtualTest` | Mudança de email antes da ativação, reenvio de convite; empresa do utilizador autenticado |
| `VagaServiceTest` | Vaga criada em rascunho, modalidade inválida, vaga de outra empresa, vaga inexistente |
| `MeServiceTest` | `/api/me` para estudante, empresa, supervisor e admin |
| `ArmazenamentoFicheirosTest`, `ValidadorPdfTest` | Gravação com hash, caminho com `..` recusado, apagar; PDF verdadeiro, vazio, falso, tipo errado |
| `ErroApiHandlerTest` | Conflito de versão responde 409 com mensagem clara |
| `GestaoEstagiosApplicationTests` | A aplicação arranca (usa a base configurada no `.env`, que tem de estar ligada) |

Os relatórios ficam em `target/surefire-reports/`.

## 6.2 Verificar o esquema

```bash
bash scripts/verificar-esquema.sh
```

Cria a base `gestao_estagios_e2e`, arranca a aplicação na porta 8099 contra ela e confirma que arrancou.
Imprime `ESQUEMA OK` ou `ESQUEMA FALHOU` com a causa. A base é apagada no fim.

**Quando usar:** sempre que se cria uma migration nova.

## 6.3 Percurso completo da Fase 1 (e2e)

```bash
bash scripts/e2e-fase1.sh
```

O script:

1. Cria uma base temporária `gestao_estagios_e2e` e uma pasta de ficheiros temporária.
2. Compila e arranca a aplicação na porta **8099** (não interfere com a aplicação de desenvolvimento na 8080).
3. Executa o percurso abaixo, imprimindo `OK` ou `FALHOU` em cada passo.
4. Apaga a base e os ficheiros no fim, **mesmo que algo falhe**.

Requisitos: `.env` preenchido (incluindo as `BOOTSTRAP_ADMIN_*`), `psql`, `curl` e `python3`.
O utilizador da base tem de poder criar bases.

O que o percurso cobre:

- ADMIN entra, troca a senha e cria a conta da coordenação (email repetido com maiúsculas → 409).
- Coordenação cria curso, orientador, estudante e tipos de documento; não consegue repor a senha do ADMIN (403).
- O nº de estudante já não serve de senha (401).
- Estudante preenche o perfil (link sem https → 422), competências (repetidas com acentos → 422), CV (PNG renomeado → 422, PDF de 30 MB → 413).
- Envio de documentos, rejeição, validação em lote, tentativa de substituir documento validado (422), ficheiro substituído entretanto.
- Completude 100 % e `documentosValidados = true`.
- Orientador descarrega o CV.
- Empresa: registo, aprovação, ativação, vaga, supervisor; supervisor não gere supervisores (403).
- ADMIN: lista central, filtros, não se desativa a si próprio (422), supervisor desativado fica bloqueado de imediato (403).

Resultado esperado: todas as linhas com `OK` e nenhuma `FALHOU`.

## 6.3.1 Percurso completo da Fase 3 (IA)

```bash
bash scripts/e2e-fase3.sh
```

Arranca também o serviço Python (porta 8098, a partir de `../gestao-estagios-ia` e do venv em
`~/Projetos/Python_projects/.venv`; outro venv com `VENV=/caminho bash scripts/e2e-fase3.sh`). Verifica:
competências e cursos-alvo da vaga, vetores em segundo plano, texto do CV, recomendações (vaga certa em
primeiro), detalhe com 4 componentes, ordenação dos candidatos, acessos (403/404), recálculo e, com o Python
desligado, que o perfil continua a gravar, que tudo fica `A_CALCULAR` e que nenhuma tentativa é contada.

## 6.3.2 Percurso da segurança do login

```bash
bash scripts/e2e-seguranca.sh
```

Usa a base `gestao_estagios_e2e_seg` e arranca com `limite-ip-por-minuto=40` e a limpeza do registo de 5 em 5
segundos. Verifica: senha de 10 caracteres recusada à coordenação; 5 falhas bloqueiam (a 5.ª e as seguintes, até com a senha certa, dão 429 com a hora e os segundos);
um email inexistente também bloqueia; repor a senha tira o bloqueio; consulta do registo pelo ADMIN (filtros,
máximo 100 por página, 400 para evento desconhecido, 403 para a coordenação); a limpeza apaga só o que tem mais
de 180 dias e as tentativas sem efeito (mantém os bloqueios em curso); o caminho codificado `/auth/%6Cogin` também conta para o limite; e, no fim, o 429 com `Retry-After` registado uma vez.

Os e2e das fases 1 a 3 arrancam com `--app.seguranca.limite-ip-por-minuto=1000`, porque fazem muitos logins
seguidos.

## 6.3.3 Percurso completo da Fase 4 (estágio)

```bash
bash scripts/e2e-fase4.sh
```

Usa a base `gestao_estagios_e2e_f4` e a tarefa automática de 5 em 5 segundos. Os dias de trabalho são os 7 da
semana, para o resultado não depender do dia em que corre; para haver dias passados, o início é recuado 14 dias
por SQL. Verifica: confirmação → estágio com 7 pendências (incluindo `Falta o plano de atividades.`); preparação (404 de outra empresa, 12 meses);
início automático só depois de validar os documentos; registos (409, prazo, futuro), devolução, correção, lote
tudo-ou-nada; feriado; plano de atividades da empresa (entrega fechada e validada; as rotas das tarefas dão 404); observações; resumo com números
exatos; pedido de interrupção recusado; conclusão automática (último dia ainda registável); interrupção que
liberta novas candidaturas; quem vê o quê.

### Plano de atividades (2026-11-15)

```bash
bash scripts/e2e-plano.sh
```

Usa a base `gestao_estagios_e2e_plano` e a porta 8091. Verifica: sem plano o estágio não começa (pendência);
modelo da empresa aplicado com os prazos a partir do início; o estágio começa; entrega com anexo PDF, entrega
fechada (422 ao repetir, 405 no PUT); anexo só para quem vê a atividade; fila do supervisor; rejeitar (400 sem
comentário), novo prazo e segunda entrega validada; prazo falhado marcado pela tarefa automática; avisos
`PLANO_ALTERADO`, `ATIVIDADE_SUBMETIDA`, `ATIVIDADE_DECIDIDA` e `ATIVIDADE_NAO_ENTREGUE`; resumo; plano alterado
depois do início; as rotas das tarefas já não existem.

**Todos os e2e esperam pela linha "Conta inicial de administrador criada"** antes do primeiro pedido: o
admin é criado logo **depois** de "Started", e um login demasiado cedo dava 401 de vez em quando.

## 6.3.4 Percurso da Fase 5A (presença)

```bash
bash scripts/e2e-fase5a.sh
```

Usa a base `gestao_estagios_e2e_f5a`. Verifica:
- **Preparação:** com local e horário (menos de 80 h → 422; presencial sem local → 422; horas semanais calculadas).
- **Privacidade do local:** o estudante não vê o local do estágio.
- **"Cheguei":** dentro do raio; uma segunda entrada → 409.
- **"Saí":** longe do local → `FORA_DO_LOCAL`. O supervisor vê as coordenadas e a distância; o estudante só os avisos.
- **Registo tardio:** para hoje → 422; para ontem → `SEM_MARCACAO`.
- **Faltas:** "Marcar falta"; a falta não se altera; num registo validado → 422.
- **Horário:** mudança de horário pelo supervisor, com histórico.
- **Resumo:** pontualidade de chegada e avisos.

## 6.3.5 Percurso da Fase 5B (avaliação)

```bash
bash scripts/e2e-fase5b.sh
```

Usa a base `gestao_estagios_e2e_f5b`. Para chegar às 80 h sem esperar dias reais, os 10 dias de registos validados entram por SQL. Verifica:
- **Avaliação:** nasce no início do estágio; a ficha fica bloqueada antes do fim.
- **Ficha:** sugestão de assiduidade e prova; 8 critérios obrigatórios; resultado; o estudante só a vê depois de submetida.
- **Relatório:** o supervisor não o vê; o orientador sim.
- **Classificação e fecho:** sem G → 422; com tudo → APROVADO com h = ficha × 4. O estudante vê a nota e o supervisor não. O relatório não se substitui depois do fecho.
- **Reabertura:** a nota é recalculada e o histórico regista FECHADA, REABERTA e FECHADA.
- **Segundo estudante sem ficha nem relatório:** fecha como REPROVADO.
- **Lista do orientador:** mostra as suas avaliações.

## 6.3.6 Percurso da Fase 6 (notificações)

```bash
bash scripts/e2e-fase6.sh
```

Usa a base `gestao_estagios_e2e_f6` e a porta 8093, com o **email desligado** (`--spring.mail.host=`). Verifica:
- **Credenciais:** com o email desligado, a senha e o link de ativação vêm na resposta (`credenciaisEnviadas: false`).
- **Avisos de cada pessoa:** empresa registada (ADMIN), documentos validados, candidatura nova (empresa), entrevista, oferta, resposta à oferta, orientador atribuído, estágio iniciado (estudante, supervisor e orientador), registo devolvido com o motivo.
- **Quem faz a ação não recebe aviso dela** (o estudante não é avisado da sua candidatura; a empresa não é avisada da entrevista que marcou).
- **Contagem e lidos:** a contagem desce ao marcar um aviso; "marcar todos" põe-na a zero; o aviso de outra pessoa dá 404; a página tem no máximo 50.
- **Tempo real:** a ligação SSE do supervisor recebe `contagem` ao ligar e a atividade submetida (`event:notificacao`, `ATIVIDADE_SUBMETIDA`) no momento; sem token dá 401.
- **Email desligado:** não ficam emails pendentes na fila; o log não tem erros.

O teste `AvisoDepoisDoCommitTest` (unitário, com a base do `.env`) confirma que uma operação desfeita não gera aviso.

> Todos os scripts `e2e-*.sh` arrancam a aplicação com `--spring.mail.host=`: mesmo com o email configurado no `.env`, nunca enviam emails reais e continuam a ver as senhas nas respostas.

## 6.3.7 Percurso da área do ADMIN

```bash
bash scripts/e2e-admin.sh
```

Usa a base `gestao_estagios_e2e_admin` e a porta 8092, com o email desligado. Verifica o painel (e o 403 da coordenação), a empresa por aprovar e a "conta por ativar", criar um segundo ADMIN, as proteções (própria conta, último ADMIN), repor a senha de um ADMIN sem email (422) e pela coordenação (403), os bloqueios em curso depois de 5 falhas (também em "bloqueada até" e no painel), o link inventado (400) e os emails falhados.

**Todos os testes que arrancam o Spring correm numa base temporária vazia** (`apoio/BaseTemporaria`, credenciais do `.env`, criada e apagada pelo próprio teste com `@DynamicPropertySource` e `@AfterAll`), com o ADMIN inicial desligado. Nunca usam a base de desenvolvimento `gestao_estagios`: se usassem, o Flyway aplicaria lá as migrações de um ramo ainda por juntar (aconteceu com a V22 a 2026-11-20). O teste `apoio/TestesUsamBaseTemporariaTest` falha se um `@SpringBootTest` novo não definir a sua base. O utilizador da base precisa de poder criar bases.

> Os testes de integração chamam-se `*IntegracaoTest` (e não `*IT`): o Maven só corre automaticamente as classes que terminam em `Test`.

**Testes unitários com a base de dados à parte:** os testes que arrancam a aplicação podem correr numa base própria, para não mexerem na base de desenvolvimento:

```bash
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/gestao_estagios_fase5 ./mvnw -o test
```

## 6.3.8 Percurso do estágio interno (2026-11-23)

```bash
bash scripts/e2e-estagio-interno.sh
```

Base `gestao_estagios_e2e_interno`, porta 8090. Verifica: o plano EISI do curso (só a coordenação o grava, 80 h); a previsão
(18/02 a 6 h por dia); a data de fim antes do fim do plano (422); a criação (interno, setor, sem pendências); o estudante vê
«INSUTEC» e o fim do plano; as horas dos 7 módulos no plano; os prazos pelas horas e o recálculo ao mudar o horário em
preparação; o INSUTEC fora da lista de empresas; os avisos ao estudante e ao professor; sem sessões de acompanhamento (404);
a ficha preenchida pelo professor sem PDF, com o setor do estágio (o estágio é dado por terminado por SQL).

## 6.4 Testes manuais

Ver o [Guia da API](api/README.md): explica como configurar o Postman, obter o token e testar cada rota, com
exemplos de pedidos, respostas e erros. Há um percurso recomendado em [api/README.md](api/README.md#7-percurso-de-teste-recomendado).

## 6.5 Ao acrescentar uma funcionalidade

1. Escrever os testes unitários do serviço novo (`src/test/java/...`, seguindo os existentes; `apoio/Fabrica.java` cria objetos de teste).
2. Se houver migration nova, correr `scripts/verificar-esquema.sh`.
3. Criar ou alargar um script e2e da fase (ex.: `scripts/e2e-fase2.sh`, com a mesma estrutura do da Fase 1).
4. Atualizar esta página e o guia da API.
