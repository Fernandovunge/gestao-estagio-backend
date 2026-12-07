# 5. Instalação e configuração

## 5.1 O que é preciso instalar

| Programa | Versão | Para quê | Como confirmar |
|---|---|---|---|
| Java (JDK) | 21 | Correr a aplicação | `java -version` |
| PostgreSQL | 16 (ou 15+) com a extensão **pgvector** | Base de dados | `psql --version` |
| Git | qualquer | Obter o código | `git --version` |
| Postman ou Insomnia (opcional) | — | Testar a API com interface gráfica | — |
| curl e Python 3 (opcional) | — | Correr os scripts de teste em `scripts/` | `curl --version`, `python3 --version` |

O Maven **não** é preciso: o projeto traz o `mvnw`, que o descarrega sozinho.

> **pgvector:** em Ubuntu/Debian instala-se com `sudo apt install postgresql-16-pgvector`. Sem ele, a migration
> `V1` falha e a aplicação não arranca.

## 5.2 Preparar a base de dados

```bash
# Entrar no PostgreSQL como administrador e criar a base
sudo -u postgres psql -c "CREATE DATABASE gestao_estagios;"
```

Não é preciso criar tabelas: o Flyway cria-as no primeiro arranque.
O nome da base (`gestao_estagios`) está fixo em `application.yaml`.

## 5.3 Configurar o `.env`

Copiar o modelo e preencher:

```bash
cp .env.example .env
```

| Variável | Obrigatória | Exemplo | Para quê |
|---|---|---|---|
| `DB_HOST` | sim | `localhost` | Servidor do PostgreSQL |
| `DB_PORT` | sim | `5432` | Porta do PostgreSQL |
| `DB_USER` | sim | `postgres` | Utilizador da base |
| `DB_PASSWORD` | sim | `segredo` | Senha da base |
| `JWT_SECRET` | sim | (gerar, ver abaixo) | Chave que assina os tokens. Base64, **mínimo 32 bytes**. |
| `BOOTSTRAP_ADMIN_NOME` | no 1º arranque | `Administrador` | Nome do primeiro ADMIN |
| `BOOTSTRAP_ADMIN_EMAIL` | no 1º arranque | `admin@insutec.ao` | Email do primeiro ADMIN |
| `BOOTSTRAP_ADMIN_SENHA` | no 1º arranque | `Arranque#Insutec27` | Senha inicial: [senha forte](api/autenticacao.md#senha-forte-2026-11-20) com **12+ caracteres** (maiúscula, minúscula, algarismo e símbolo, sem sequências nem o nome ou o email), máx. 72 bytes. Tem de ser trocada no 1º login. |
| `FRONTEND_URL` | não | `http://localhost:4200` | Origem autorizada no CORS e base do link de convite das empresas |
| `STORAGE_DIR` | não | `./storage` | Pasta onde ficam os PDFs |
| `SERVER_PORT` | não | `8080` | Porta da API |
| `IA_URL` | não | `http://127.0.0.1:8001` | Endereço do serviço de IA (Python) |
| `MAIL_HOST` | não | `smtp-relay.brevo.com` | Servidor de email (Fase 6). **Vazio = email desligado**: as senhas temporárias e os links de convite aparecem na resposta |
| `MAIL_PORT` | não | `587` | Porta SMTP (STARTTLS) |
| `MAIL_USERNAME` | com email | `xxxxxx@smtp-brevo.com` | Login SMTP do Brevo (no Gmail: o email da conta) |
| `MAIL_PASSWORD` | com email | (chave SMTP) | **Chave SMTP** do Brevo (no Gmail: senha de aplicação de 16 letras, nunca a senha normal). Ver [api/notificacoes.md](api/notificacoes.md#email-configuração) |
| `APP_EMAIL_REMETENTE` | com o Brevo | `Gestão de Estágios INSUTEC <remetente@exemplo.ao>` | Nome e endereço do remetente; tem de estar confirmado no Brevo (vazio = `MAIL_USERNAME`, que só serve no Gmail) |
| `IA_CHAVE_SERVICO` | não | (gerar: `openssl rand -hex 24`) | Chave partilhada com o serviço de IA. **Vazia = IA desligada** (a aplicação funciona; compatibilidade e recomendações ficam "a calcular") |

Gerar a chave JWT:

```bash
openssl rand -base64 48
```

> As três variáveis `BOOTSTRAP_ADMIN_*` têm de estar **todas preenchidas ou todas vazias**. Depois de existir
> um ADMIN, são ignoradas (podem ficar ou ser apagadas).

> O `.env` está no `.gitignore`: **nunca** deve ir para o git.

## 5.4 Arrancar

```bash
./mvnw spring-boot:run
```

Ou, no IDE, correr a classe `GestaoEstagiosApplication`.

Sinais de que arrancou bem (no terminal):

- `Successfully applied N migrations` (só na primeira vez ou quando há migrations novas)
- `Conta inicial de administrador criada com sucesso.` (só na primeira vez)
- `Started GestaoEstagiosApplication in … seconds`

Confirmar no browser ou com curl:

```bash
curl http://localhost:8080/actuator/health
# {"groups":["liveness","readiness"],"status":"UP"}
```

## 5.5 Serviço de IA (Python)

A compatibilidade e as recomendações (Fase 3) precisam do serviço `gestao-estagios-ia`, na pasta ao lado
do backend. Detalhes no README desse projeto.

```bash
cd ../gestao-estagios-ia
source ~/Projetos/Python_projects/.venv/bin/activate   # ou outro venv com Python 3.12
pip install -r requirements.txt
cp .env.example .env        # pôr em IA_CHAVE_SERVICO a mesma chave do .env do backend
uvicorn app.main:app --host 127.0.0.1 --port 8001
```

Na primeira vez o modelo (`paraphrase-multilingual-MiniLM-L12-v2`, ~470 MB) é descarregado; depois é lido da
cache local. Confirmar: `curl 127.0.0.1:8001/v1/saude` → `"dimensao": 384`; no backend,
`GET /api/ia/estado` (ADMIN) → `"servico": "DISPONIVEL"`.

Afinações em `application.yaml` (`app.ia`): `intervalo-ms` (10 000), `lote` (20), `max-tentativas` (5),
`candidatos-recomendacao` (100), `semelhanca-minima`/`maxima` (0,30/0,85), `pesos` (50/30/10/10),
`localizacao-ignorar` ([angola]). Depois de trocar o modelo: `POST /api/ia/recalcular`.

## 5.6 Segurança do login

Valores em `application.yaml` (`app.seguranca`), que se podem mudar sem tocar no código:

| Chave | Padrão | Para quê |
|---|---|---|
| `max-falhas-login` | 5 | Falhas seguidas no mesmo identificador até bloquear |
| `bloqueio-minutos` | 15 | Duração do bloqueio (e janela em que as falhas se somam) |
| `limite-ip-por-minuto` | 20 | Pedidos por minuto e por IP ao login e à troca de senha (429 a mais) |
| `senha-minima-gestao` | 12 | Tamanho mínimo da senha para ADMIN e coordenação |
| `retencao-acessos-dias` | 180 | Quantos dias se guarda o registo de acessos |
| `limpeza-acessos-cron` | `0 0 3 * * *` | Quando corre a limpeza do registo (hora de Luanda) |

**Atrás de um proxy (nginx, Apache, balanceador):** o limite por IP e o registo de acessos usam o IP de quem
liga à aplicação. Atrás de um proxy esse IP é sempre o do proxy — todos os utilizadores partilhariam o mesmo
limite de 20 por minuto. Nesse caso, acrescentar ao `application.yaml` (ou como argumento
`--server.forward-headers-strategy=native`):

```yaml
server:
  forward-headers-strategy: native
```

e configurar o proxy para enviar `X-Forwarded-For`. A aplicação **não** lê este cabeçalho sem esta opção, porque
sem proxy qualquer pessoa o poderia falsificar.

O limite por IP fica só em memória (recomeça ao reiniciar a aplicação); o bloqueio por falhas fica na base de
dados (sobrevive a reinícios).

### Estágio (Fase 4)

Em `app.estagios`: `prazo-registo-dias` (3), `prazo-correcao-dias` (3),
`prazo-editar-observacao-horas` (24), `duracao-maxima-meses` (12) e `transicoes-cron` (`0 5 * * * *`, de hora a
hora, hora de Luanda: início e conclusão automáticos e, desde 2026-11-15, os prazos do plano de atividades — "não
entregue" e o lembrete de 2 dias). `inicio-cron` (por omissão `30 * * * * *`, a cada minuto, só na anotação): inicia
os estágios que começam **hoje** à hora de entrada; a consulta só devolve esses, por isso é leve.

Uploads: `spring.servlet.multipart.max-file-size` 10MB por ficheiro e `max-request-size` 31MB por pedido (a entrega
de uma atividade leva até 3 anexos de 10 MB).

**Fase 5A:** `app.estagios.tolerancia-minutos` (15) para os avisos de atraso e de saída antecipada, e
`app.avaliacao.horas-minimas` (80, regulamento do INSUTEC), verificado na preparação.

**Fase 5B** (`app.avaliacao`): `prazo-ficha-dias` (7), `prazo-relatorio-dias` (15), `relatorio-intercalar` (false),
`nota-aprovacao` (10), `escaloes-sugestao` ([95, 85, 75, 60]) e `pesos` (A–H, todos 1). O pedido HTTP passou a
aceitar **10 MB** (`spring.servlet.multipart.max-file-size`), para o relatório final; o CV e os documentos continuam
limitados a 5 MB no código (`ArmazenamentoFicheiros`).

## 5.7 Gerar o pacote para instalar noutro servidor

```bash
./mvnw clean package
java -jar target/gestao-estagios-0.0.1-SNAPSHOT.jar
```

Qualquer valor do `.env` pode ser substituído na linha de comando, por exemplo `--server.port=9090`.

## 5.8 Problemas comuns no arranque

| Mensagem | Causa | Solução |
|---|---|---|
| `O JWT_SECRET deve conter uma chave codificada em Base64` | `JWT_SECRET` vazio ou com caracteres inválidos | Gerar com `openssl rand -base64 48` |
| `O JWT_SECRET deve ter pelo menos 32 bytes` | Chave curta | Gerar uma nova com o comando acima |
| `Configure as três variáveis do administrador inicial` | Só algumas `BOOTSTRAP_ADMIN_*` preenchidas | Preencher as três ou apagar as três |
| Log `A senha inicial do ADMIN não cumpre a política: … Conta não criada.` (a aplicação arranca, mas sem ADMIN) | `BOOTSTRAP_ADMIN_SENHA` não cumpre a senha forte (a mensagem diz que regra falhou) | Trocar a senha no `.env` e reiniciar |
| `extension "vector" is not available` | pgvector não instalado | Instalar `postgresql-16-pgvector` |
| `Migration checksum mismatch` / `Validate failed` | Uma migration já aplicada foi editada | Repor o ficheiro original e criar uma migration nova |
| `Schema-validation: missing column/table` | Entidade e esquema não batem | Criar a migration em falta |
| `Connection refused` (porta 5432) | PostgreSQL parado ou dados de ligação errados | Iniciar o PostgreSQL e rever `DB_*` |
| `Port 8080 was already in use` | Outra aplicação na porta | Mudar `SERVER_PORT` ou parar a outra aplicação |
