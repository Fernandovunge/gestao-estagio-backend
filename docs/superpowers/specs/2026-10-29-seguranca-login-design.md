# Segurança do login — desenho

**Data:** 2026-10-29
**Estado:** proposto
**Âmbito:** mini-fase entre as partes 2 e 3 da Fase 4. Fecha três lacunas do login: bloqueio por tentativas, senhas mais longas para contas de gestão e registo de acessos.

**Fora do âmbito, por decisão do utilizador:** segundo fator (TOTP) e login do ADMIN só a partir da rede INSUTEC. Ficam como melhoria posterior.

## 1. Bloqueio por tentativas falhadas

**Regra.** Cinco falhas seguidas no mesmo **identificador** bloqueiam esse identificador durante 15 minutos.

- O identificador é o que a pessoa escreve (email ou nº de estudante), com espaços cortados e em minúsculas.
- O contador é por identificador e não por conta. Assim, um email inexistente também acaba "bloqueado" e quem ataca não consegue distinguir contas reais.
- **Conta como falha:** identificador desconhecido ou senha errada.
- **Não conta como falha:** senha certa numa conta inativa.
- As falhas só se acumulam enquanto estiverem a menos de 15 minutos umas das outras. Se a última falha tiver mais de 15 minutos, a contagem recomeça do zero.
- **Durante o bloqueio**, a senha nem é verificada: a resposta é logo **401** com a mensagem genérica de hoje ("Credencias inválidas ou conta indisponivel"). Quando o bloqueio acaba, a contagem recomeça.
- **Com um login certo**, o contador desse identificador desaparece.
- **O ADMIN repor a senha de uma conta** também apaga o contador do email dessa conta, para a pessoa poder entrar logo.
- O campo atual `contaNaoBloqueada` fica como está: serve para bloqueio manual e não é usado por este mecanismo.

**Guardado na base de dados** (tabela `tentativa_login`), para sobreviver a reinícios:

| Coluna | Tipo |
|---|---|
| `identificador` | PK, até 254 caracteres |
| `falhas` | inteiro |
| `ultima_falha` | data e hora |
| `bloqueado_ate` | data e hora, pode ser vazio |

O incremento faz-se numa única instrução SQL de inserir-ou-atualizar. Dois pedidos simultâneos não perdem contagens.

**Persistência das falhas.** As falhas e o registo de acesso são gravados numa transação própria. Gravam-se mesmo quando o login responde com erro.

**Tempo de resposta igual.** O login demora o mesmo quer a conta exista quer não:
- Se o identificador não existe, a senha é verificada na mesma contra um hash BCrypt falso, calculado no arranque.
- A senha é verificada **antes** do estado da conta, para uma conta inativa não responder mais depressa.

## 2. Limite de pedidos por IP

**Regra.** No máximo 20 pedidos por minuto, por IP, a cada uma destas rotas:
- `POST /api/auth/login`;
- `POST /api/auth/alterar-senha`.

A janela é fixa de 60 segundos. Cada rota tem o seu contador.

**Pedidos a mais.** Recebem **429** com:
- o cabeçalho `Retry-After` (segundos até a janela abrir);
- a mensagem "Demasiadas tentativas. Tente novamente dentro de instantes.";
- o formato de erro habitual da API.

**Onde fica e como se implementa:**
- Fica em memória, sem biblioteca nova. Perde-se ao reiniciar, o que é aceitável.
- As janelas que já passaram são limpas de minuto a minuto.
- É um filtro HTTP que corre **antes** da autenticação.

**Origem do IP.** É `request.getRemoteAddr()`. Atrás de um proxy (produção), configura-se `server.forward-headers-strategy: native` e o Spring passa a usar o IP real. Isto fica descrito na documentação de instalação; não há código próprio para `X-Forwarded-For`, para não confiar em cabeçalhos falsificáveis.

## 3. Senha de 12+ caracteres para ADMIN e coordenação

**Regra.** Contas com papel `ADMIN` ou `INSTITUICAO` precisam de uma senha nova com pelo menos 12 caracteres.
- As outras contas continuam com mínimo de 8.
- O máximo continua a ser 72.

**Onde se verifica:**
- Em `AutenticacaoService.alterarSenha`.
- Se falhar, responde **422** "A senha deve ter pelo menos 12 caracteres para contas de administração e coordenação."
- A validação do pedido (`@Size(min = 8)`) mantém-se para todos.

**Senhas antigas mais curtas:**
- No login certo de uma conta ADMIN ou INSTITUICAO cuja senha tenha menos de 12 caracteres, o sistema marca `alteracaoSenhaObrigatoria = true` e grava.
- A resposta traz `alteracaoSenhaObrigatoria: true`, e o fluxo existente obriga a trocar a senha.

**Senhas geradas pelo sistema:** as senhas temporárias (`GeradorSenhaTemporaria`) já têm 12 caracteres e são sempre de troca obrigatória. Não muda nada.

## 4. Registo de acessos

**Tabela `registo_acesso`:**

| Coluna | Tipo | Regras |
|---|---|---|
| `id` | bigserial | |
| `usuario_id` | FK para `usuario`, `ON DELETE SET NULL` | vazio quando a conta não é identificada |
| `identificador` | até 254 caracteres | o que foi escrito, normalizado |
| `evento` | até 40 caracteres | um dos eventos abaixo |
| `ip` | até 45 caracteres | |
| `user_agent` | até 300 caracteres | cortado se for mais longo |
| `criado_em` | timestamptz | |

Índices em `criado_em` e em `usuario_id`.

**Eventos:**

| Evento | Quando |
|---|---|
| `LOGIN_SUCESSO` | login certo |
| `LOGIN_SENHA_ERRADA` | conta existe, senha errada |
| `LOGIN_IDENTIFICADOR_DESCONHECIDO` | ninguém com esse email ou número |
| `LOGIN_CONTA_INDISPONIVEL` | senha certa, conta inativa ou bloqueada manualmente |
| `LOGIN_BLOQUEADO` | tentativa durante um bloqueio por falhas |
| `BLOQUEIO_ATIVADO` | a 5.ª falha ativou o bloqueio |
| `LIMITE_IP` | pedido recusado com 429 (no máximo um registo por IP, rota e janela, para não encher a tabela) |
| `SENHA_ALTERADA` | a própria pessoa trocou a senha |
| `SENHA_ALTERACAO_FALHADA` | senha atual errada ao tentar trocar |
| `SENHA_REPOSTA` | ADMIN ou coordenação gerou uma senha nova; `usuario_id` é a conta alvo e o identificador guarda o email de quem repôs |

**Consulta (só ADMIN):** `GET /api/seguranca/acessos`.
- **Filtros opcionais:**
  - `usuarioId`;
  - `identificador` (contém, sem distinguir maiúsculas);
  - `evento`;
  - `ip`;
  - `desde`, `ate` (datas ISO).
- **Paginação:** `page`, `size` (máximo 100); ordem do mais recente para o mais antigo.
- **Resposta:** página com `id`, `usuarioId`, `nomeUsuario` (se existir), `identificador`, `evento`, `ip`, `userAgent`, `criadoEm`.
- **Erros:** um `evento` desconhecido dá **400**; outros papéis recebem **403**.

**Retenção:** uma tarefa diária, às 03:00, apaga os registos com mais de 180 dias.

## Configuração

```yaml
app:
  seguranca:
    max-falhas-login: 5
    bloqueio-minutos: 15
    limite-ip-por-minuto: 20
    senha-minima-gestao: 12
    retencao-acessos-dias: 180
    limpeza-acessos-cron: "0 0 3 * * *"
```

## Migração

`V14__seguranca_login.sql` cria `tentativa_login` e `registo_acesso`.

## Testes

**Unitários:**
- contagem e bloqueio;
- recomeço após 15 minutos;
- limpeza com login certo;
- regra dos 12 caracteres por papel;
- marcação de troca obrigatória para senha antiga curta;
- limite por IP e cálculo do `Retry-After`.

**De integração (com a base de dados):**
- 5 falhas resultam em 401 durante o bloqueio, mesmo com a senha certa;
- um identificador inexistente também bloqueia;
- 429 ao 21.º pedido;
- os eventos ficam registados com o IP;
- a rota de consulta filtra, pagina e devolve 403 a quem não é ADMIN;
- a limpeza apaga o que é antigo;
- repor a senha apaga o bloqueio.

**Ponta a ponta:** `scripts/e2e-seguranca.sh` faz o bloqueio e a consulta ao registo. Os e2e das fases 1 a 3 continuam a passar; se algum fizer muitos logins seguidos, ajusta-se o limite no perfil de testes.

## Documentação

- Atualizar `docs/api/autenticacao.md`: 429, bloqueio e regra dos 12.
- Criar `docs/api/seguranca.md`.
- Atualizar `docs/02`, `03`, `04`, `05` (proxy e IP real) e `07`, e o histórico no README.
