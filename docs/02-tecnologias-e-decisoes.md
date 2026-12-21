# 2. Tecnologias e decisões

Este documento responde a duas perguntas: **o que se usa** e **porque se usa**.
Quando se acrescentar uma biblioteca ou se tomar uma decisão de desenho, deve entrar aqui uma linha nova com a justificação.

## 2.1 Tecnologias em uso

| Tecnologia | Versão | Para que serve | Porque foi escolhida |
|---|---|---|---|
| **Java** | 21 (LTS) | Linguagem do backend | Versão de suporte longo (LTS): recebe correções durante anos. Traz `record` (usado em todos os DTOs, menos código repetido) e `switch` com padrões. |
| **Spring Boot** | 4.1.1 | Base da aplicação: servidor web, injeção de dependências, configuração | É o padrão de mercado em Java para APIs: muita documentação, segurança madura e integração direta com base de dados, validação e testes. Arranca com um servidor embutido (não é preciso instalar Tomcat à parte). |
| **Spring Web MVC** | (do Boot) | Recebe os pedidos HTTP e encaminha-os para os controllers | Modelo simples "um pedido = uma thread", suficiente para o volume esperado de uma instituição. |
| **Spring Security** + **OAuth2 Resource Server** | (do Boot) | Autenticação por token JWT e controlo de acesso por papel | Evita escrever segurança à mão. O "resource server" já sabe ler e validar tokens JWT em cada pedido. |
| **Nimbus JOSE + JWT** | (do Boot) | Gerar e assinar os tokens | Vem com o resource server; é a biblioteca de JWT usada pelo próprio Spring. |
| **BCrypt** | (do Security) | Guardar senhas de forma irreversível | Algoritmo lento de propósito e com "sal" automático: mesmo que a base de dados fuja, as senhas não se leem. |
| **Spring Data JPA** + **Hibernate** | (do Boot) | Ler e gravar na base de dados com objetos Java | Os repositórios (`findByEmail`, etc.) são gerados a partir do nome do método, o que poupa SQL repetitivo. Consultas especiais usam `@Query`. |
| **PostgreSQL** | 16 | Base de dados | Robusta, gratuita, com `jsonb` (usado nos detalhes da verificação automática de documentos) e com a extensão **pgvector**. |
| **pgvector** | extensão | Guardar vetores (embeddings) para pesquisa por semelhança | Ativada já na migration `V1`, a pensar na Fase 3: a IA vai comparar perfis e vagas por semelhança de significado, e o pgvector faz isso dentro da própria base de dados, sem precisar de outra base. |
| **Flyway** | (do Boot) | Versionar o esquema da base de dados (`V1__…sql`, `V2__…sql`…) | Cada alteração à base fica num ficheiro numerado no git. Qualquer máquina chega ao mesmo esquema só arrancando a aplicação. |
| **Bean Validation** (Jakarta Validation) | (do Boot) | Validar os dados recebidos (`@NotBlank`, `@Size`, `@Email`…) | As regras ficam escritas ao lado dos campos e o erro é devolvido automaticamente com a mensagem definida. |
| **Lombok** | (do Boot) | Gerar getters/setters nas entidades | Reduz código repetitivo nas classes de entidade. |
| **dotenv-java** | 3.2.0 | Ler o ficheiro `.env` | As credenciais ficam fora do código e fora do git. O Spring importa o `.env` através de `spring.config.import`. |
| **Spring Boot Actuator** | (do Boot) | Rota `/actuator/health` | Permite verificar se a aplicação está viva (útil para monitorização e para scripts de teste). Só `health` e `info` estão expostos. |
| **Spring Boot DevTools** | (do Boot) | Reinício automático em desenvolvimento | Acelera o desenvolvimento; não entra na versão de produção (`optional` e `runtime`). |
| **JUnit 5 + Mockito** | (do Boot) | Testes unitários | Padrão em Java. O Mockito permite testar as regras de negócio sem base de dados. |
| **Maven** (com `mvnw`) | wrapper | Compilar, testar e empacotar | O `mvnw` descarrega a versão certa do Maven sozinho: não é preciso instalá-lo. |
| **Python + FastAPI + sentence-transformers** | 3.12 · 0.143 · 6.1 | Serviço de IA separado (`../gestao-estagios-ia`): transforma textos em vetores | As bibliotecas de IA estão no ecossistema Python. O modelo `paraphrase-multilingual-MiniLM-L12-v2` (384 números por texto) entende português, é pequeno e corre na GPU ou no processador. |
| **pypdf** | 6.21 | Extrair o texto dos CVs em PDF (no serviço Python) | Puro Python, sem programas externos. Um CV digitalizado (imagem) não tem texto; ler esses exigiria OCR. |
| **RestClient** (Spring) | (do Boot) | O Spring chamar o serviço Python | Já vem com o Spring; com tempos-limite curtos para nunca prender a aplicação. |
| **Spring Mail** (Jakarta Mail) | (do Boot) | Enviar emails por SMTP (Fase 6) | O SMTP é um padrão: o mesmo código serve para o Brevo (escolhido) ou para o Gmail, mudando só o `.env`. Sem `MAIL_HOST` o email fica desligado. |
| **OpenHTMLtoPDF** + **PDFBox** | 1.1.100 · 3.0.8 | Gerar os relatórios em PDF a partir de XHTML | Desenho em HTML e CSS (fácil de manter), letras embutidas, numeração de páginas e cabeçalhos de tabela repetidos; PDFBox já era usado na validação dos PDF. |
| **FastExcel** | 0.20.2 | Gerar os relatórios em Excel (.xlsx) | Pequena e rápida, sem o peso do Apache POI. O leitor (`fastexcel-reader`) só entra nos testes. |
| **SSE** (`SseEmitter`, do Spring MVC) | (do Boot) | Avisos em tempo real (Fase 6) | Já vem com o Spring MVC: uma ligação HTTP normal que o servidor mantém aberta. Não precisa de WebSocket nem de biblioteca nova. |
| **Bash + curl + Python 3** | — | Scripts de teste de ponta a ponta (`scripts/`) | Ferramentas que existem em qualquer Linux; os scripts testam a API como um cliente real. |

### Planeadas (ainda não presentes neste repositório)

| Tecnologia | Fase | Para quê |
|---|---|---|
| Angular | — | Frontend, em projeto separado (`../gestao-estagios-fd`). |

## 2.2 Decisões de desenho (e porquê)

### Segurança e contas

| Decisão | Porquê |
|---|---|
| **Autenticação por token JWT, sem sessão no servidor** (`STATELESS`) | O frontend Angular é uma aplicação separada; um token no cabeçalho `Authorization` é a forma mais simples de autenticar cada pedido. Sem sessões, o servidor não guarda estado e pode ser replicado. |
| **Token assinado com HS256 e chave secreta em Base64 (mín. 32 bytes)** | Há um só serviço a emitir e a validar tokens, por isso uma chave simétrica basta. A aplicação recusa arrancar se a chave for curta ou inválida. |
| **Token válido 1 hora e meia** | Equilíbrio entre comodidade e risco: um token roubado deixa de servir em pouco tempo. |
| **O token leva o ID do utilizador, os papéis e a marca `alteracaoSenhaObrigatoria`** | O servidor sabe quem é e o que pode fazer sem ir à base de dados para cada verificação de papel. |
| **Mesmo com token válido, cada pedido confirma na base de dados que a conta está ativa** | Desativar uma conta tem efeito imediato. Sem esta verificação, a pessoa continuaria a usar o sistema até o token expirar. |
| **Senha temporária aleatória (12 caracteres, sem `0 O o 1 l I`) em vez do nº de estudante** | O nº de estudante é conhecido por colegas, por isso não serve de senha. Os caracteres ambíguos foram retirados porque a senha pode ser ditada ou copiada à mão. |
| **Senha temporária enviada por email; na resposta só se o email falhar** (Fase 6) | Antes da Fase 6 a senha aparecia sempre na resposta e quem criava a conta entregava-a. Agora vai por email ao dono (`credenciaisEnviadas: true`); se o email estiver desligado ou falhar, volta a aparecer na resposta, uma única vez. A base de dados guarda só o hash. |
| **Troca de senha obrigatória no primeiro acesso** | Quem criou a conta viu a senha temporária; só o dono deve conhecer a senha final. Enquanto não a trocar, todas as rotas (exceto a troca) dão 403. |
| **Empresas ativam a conta por um link com token de 48 h** (até 2026-12-04; ver a linha seguinte) | A empresa regista-se sozinha e é o ADMIN que a aprova. O link prova que quem define a senha recebeu o convite. O token é aleatório (32 bytes) e é apagado depois de usado. |
| **A empresa escolhe a senha no registo** (2026-12-04) | A conta nasce no registo, inativa, com a senha escolhida; a aprovação do ADMIN ativa-a e a empresa entra sem link nem troca obrigatória (troca quando quiser). O convite fica só para os registos antigos, sem senha. O link provava que o email era da empresa; agora essa verificação é a análise do ADMIN antes de aprovar. Para não saltar a aprovação, ativar em Contas a conta de uma empresa por aprovar ou desativada dá 422. |
| **ADMIN inicial criado a partir do `.env`, só se ainda não existir nenhum ADMIN** | Resolve o "ovo e galinha" (é preciso um admin para criar os outros) sem deixar senhas no código. Exige a senha forte com 12+ caracteres. |
| **O ADMIN não se pode desativar, e o último ADMIN ativo não pode ser desativado** | Evita que o sistema fique sem ninguém para o administrar. Desde a área do ADMIN (2026-11-04) a verificação bloqueia as contas ADMIN ativas (`SELECT … FOR UPDATE`): dois administradores a desativarem-se um ao outro ao mesmo tempo não deixam zero. Antes, as duas contagens passavam ao mesmo tempo (reproduzido num teste). |
| **5 falhas seguidas bloqueiam o identificador 15 min, mesmo que a conta não exista** | Trava quem tenta adivinhar senhas. Contar por identificador escrito (e não por conta) faz com que um email inexistente se comporte como um real: não se descobre que emails têm conta. Pelo mesmo motivo, o login verifica a senha contra um hash falso quando a conta não existe, para demorar o mesmo. |
| **O login suspenso diz até quando (429 com a hora e os segundos)** (2026-12-15) | Antes respondia 401 com a mesma mensagem de uma senha errada; a pessoa continuava a tentar sem perceber (18 tentativas em 10 s num teste real). Dizer que está suspenso não revela se o email tem conta, porque os identificadores que não existem são suspensos da mesma forma. A conta desativada pelo ADMIN continua com o 401 geral. |
| **Contador de falhas na base de dados; limite por IP em memória** | O bloqueio tem de sobreviver a um reinício (senão bastava reiniciar para desbloquear). O limite por IP é só um travão de volume: perder a contagem ao reiniciar não tem importância, e assim não é preciso Redis nem biblioteca nova. |
| **Limite de 20 pedidos/minuto por IP ao login e à troca de senha (429)** | Trava ataques automáticos que mudam de identificador a cada tentativa, que o bloqueio por identificador não apanharia. 20 chega para uma sala de aula atrás do mesmo router. |
| **Senha de 12+ caracteres para ADMIN e coordenação; 8 para os restantes** | São as contas que veem e decidem sobre todos os estudantes. Quem tem uma senha antiga curta é obrigado a trocá-la no login seguinte (o sistema só vê o tamanho da senha nesse momento). |
| **Senha forte em todas as entradas (2026-11-20):** maiúscula, minúscula, algarismo e símbolo; sem 4 caracteres seguidos repetidos ou em sequência; sem partes do nome ou do email. Uma regra única (`PoliticaSenha`), espelhada no frontend com uma lista ao vivo | Pedido do utilizador: `00000000`, `12345646` ou `aaaaaa` eram aceites. A regra aplica-se só a senhas novas, para não trancar quem não tem email; as senhas temporárias também a cumprem. O utilizador dispensou a lista de senhas comuns. Um ADMIN inicial com senha fraca na configuração não é criado (o motivo fica no log, sem a senha). |
| **Registo de acessos (logins, falhas, bloqueios, senhas) visível ao ADMIN, guardado 180 dias** | Permite perceber um ataque ou um acesso suspeito. Cada registo é gravado numa transação própria, para ficar mesmo quando o pedido acaba em erro. 180 dias limita os dados pessoais guardados. |
| **Sem segundo fator (TOTP) por agora** | Decisão do utilizador: fica como melhoria posterior (ver [07](07-estado-e-proximas-fases.md)). |
| **Recurso de outra empresa/instituição → 404 (e não 403)** | Não revela que o recurso existe. Ex.: uma empresa que tenta mexer no supervisor de outra recebe "não encontrado". |

### Dados e regras de negócio

| Decisão | Porquê |
|---|---|
| **Esquema da base gerido só pelo Flyway; Hibernate em modo `validate`** | O Hibernate nunca altera tabelas sozinho; só confirma que as entidades batem com o esquema. Se não baterem, a aplicação não arranca, e o erro aparece logo em desenvolvimento e não em produção. |
| **`clean-disabled: true` e migrations nunca editadas depois de aplicadas** | Impede apagar a base por engano. Qualquer mudança é uma migration nova (`V13__…`). Exceção única: em 2026-11-01 reescreveram-se todas de raiz, em português, com as bases recriadas (eram dados de teste). |
| **`open-in-view: false`** | A ligação à base fecha no fim do serviço. Os DTOs são montados dentro da transação, o que evita consultas escondidas durante a escrita da resposta e o erro `LazyInitializationException`. |
| **DTOs (`record`) em vez de devolver entidades** | A API só mostra o que deve (ex.: nunca o hash da senha) e o formato da resposta não muda quando a tabela muda. |
| **Normalização de emails (minúsculas, sem espaços)** | `Ana@INSUTEC.ao` e `ana@insutec.ao` são a mesma conta: evita duplicados e problemas no login. |
| **Catálogo de competências com chave normalizada** (minúsculas, sem acentos, espaços únicos) | "Comunicação", "comunicacao" e " COMUNICAÇÃO " passam a ser a mesma competência. Isto é essencial para a IA da Fase 3 comparar estudantes e vagas. |
| **Competências e idiomas: o `PUT` substitui a lista inteira** | É mais simples para o frontend (envia o estado final) e evita rotas separadas para adicionar, alterar e remover. |
| **Percentagem de completude com 9 itens de peso igual** | É simples de explicar ao estudante ("faltam 2 de 9") e indica exatamente o que falta. |
| **Uma instituição por registo (`instituicao_id`), assumindo hoje só o INSUTEC** | O sistema arranca com uma instituição, mas as tabelas já estão prontas para várias, sem refazer o modelo. |

### Candidaturas (Fase 2)

| Decisão | Porquê |
|---|---|
| **A empresa conduz a seleção (triagem → entrevista → oferta); a coordenação acompanha sem aprovar passos** | Evita o gargalo da escola. O controlo institucional fica onde importa: documentos validados e orientador atribuído antes de o estágio começar (Fase 4). |
| **Aprovada ≠ confirmada ≠ estágio** | A empresa quer, o estudante aceita, e a escola e a empresa completam o resto. Cada passo tem um responsável claro. |
| **Uma entrevista por candidatura, reagendável** | É o caso comum em estágios. Várias rondas complicariam o modelo sem necessidade. Podem ser acrescentadas depois. |
| **Máximo de 5 candidaturas ativas (configurável)** | Com a IA a sugerir as vagas mais compatíveis, 5 chegam. Evita candidaturas "a tudo" e respeita o tempo das empresas. |
| **Retiradas e encerramentos automáticos** | Quando o estudante confirma uma oferta, as outras empresas deixam de ter um candidato que já não está disponível. Quando a vaga fica cheia, os restantes candidatos sabem logo. |
| **A empresa define o prazo de resposta (padrão 5 dias, máx. 30)** | A empresa conhece a sua urgência. O limite máximo evita bloquear o estudante e o lugar indefinidamente. |
| **Ofertas limitadas aos lugares livres** | Qualquer oferta pode ser confirmada: o estudante nunca aceita um lugar que já não existe. |
| **Histórico de todas as transições, com origem** | É a base das notificações (Fase 6) e das métricas (Fase 7), sem ter de reconstruir o passado. |
| **Documentos visíveis para a empresa por tipo, decididos pela coordenação** | As declarações de frequência e de notas ajudam a empresa a avaliar. O BI e outros documentos pessoais ficam entre o estudante e a escola. |

### Compatibilidade e IA (Fase 3)

| Decisão | Porquê |
|---|---|
| **O Python só calcula vetores; o resto fica no Spring e no PostgreSQL** | O Python não guarda nada nem acede à base. Os vetores ficam no pgvector, que calcula a semelhança dentro da base (rápido, com índice HNSW), e a pontuação é composta no Spring. Assim o Python pode ser reiniciado ou trocado sem perder dados, e nenhum pedido de um utilizador fica à espera da IA. |
| **O perfil do estudante é calculado logo e passa à frente na fila** (2026-12-16) | Depois de gravar o perfil, o estudante esperava pela volta de 10 s e, com vagas novas na fila, até mais de um minuto; as recomendações desapareciam («a calcular») e era preciso recarregar. Agora: o cálculo arranca logo depois de gravado, numa linha própria (quem grava não espera e pedidos seguidos juntam-se num só); `ESTUDANTE` e `INTERESSES` vão primeiro na fila; o vetor anterior do mesmo modelo serve enquanto o novo é calculado; e o evento SSE `compatibilidade` atualiza a página. Sem custo extra: é o mesmo cálculo, mais cedo, e nenhuma página pergunta ao servidor repetidamente (há só um segundo pedido aos 20 s se o evento não chegar). Encurtar o intervalo de 10 s foi rejeitado: carga constante e o perfil continuaria atrás das vagas. |
| **Vetores calculados em segundo plano** | Gravar um perfil ou uma vaga só marca o vetor como pendente. Uma tarefa trata os pendentes a cada 10 s. Se o Python estiver desligado, nada falha: a compatibilidade fica "a calcular" e as tentativas não contam (só contam erros causados pelos dados). |
| ~~**Pontuação em 4 componentes explicadas**~~ (substituída em 2026-12-10 pelas três fases, abaixo) (semelhança 50, competências 30, académico 10, preferências 10) | Um número sozinho não diz nada ao estudante nem à empresa. Cada componente traz a percentagem e uma frase ("Falta: Docker"), e o frontend pode mostrar o detalhe. Os pesos são configuráveis. |
| ~~**Componente sem dados é "não avaliada" e o peso passa para as outras**~~ (substituída em 2026-12-10: o que falta conta 0, ver abaixo) | Uma vaga sem competências não deve penalizar ninguém: a compatibilidade usa o que existe. |
| **A semelhança é reescalada (0,30 → 0 %, 0,85 → 100 %)** | O cosseno entre textos raramente fica abaixo de 0,3 ou acima de 0,85; sem reescala, quase tudo pareceria "60 %". |
| **Textos longos partidos em blocos** | O modelo só lê ~128 palavras de cada vez; o vetor de um CV é a média dos vetores dos blocos, para o fim do CV também contar. |
| **A empresa só vê a compatibilidade de quem se candidatou** | Privacidade. Ver estudantes recomendados que não se candidataram ("procura de talentos") fica para depois, com consentimento. |
| **Compatibilidade em três fases** (2026-12-10: elegibilidade; P = Σ wᵢ × Cᵢ com CC01 25, CC02 30, CC03 20, CC04 15, CC05 10; Score = 0,6 × P + 0,4 × S) | Qualquer pessoa pode refazer no ecrã a conta de qualquer vaga com os números mostrados. Cada resposta traz a conta, o porquê de cada critério e, ao estudante, até 3 sugestões com o ganho exato («Só se for verdade»). |
| **O que falta conta 0, com pesos fixos** (2026-12-10) | Repartir o peso dos critérios sem dados fazia um perfil vazio parecer muito compatível (82 % só com o curso). Agora o Score sobe à medida que o estudante preenche o perfil; a semelhança só conta com texto do próprio estudante (resumo, CV ou competências). Uma vaga sem competências tira os mesmos 30 pontos a todos, sem mudar a ordem. As candidaturas ativas são recalculadas no arranque (V34). |
| **Competência obrigatória em falta não exclui** (desvio assumido face à 2.5.2) | Excluir por uma só competência deixava de fora estudantes que a empresa gostaria de ver; conta 0 no CC02 e a explicação diz o que falta. Só excluem os requisitos que a empresa marca como obrigatórios (só os cursos indicados, ano mínimo, modalidade). |
| **Excluído vê a vaga mas não se pode candidatar** | Saber porquê e o que fazer é mais útil do que a vaga desaparecer. A vaga não entra nas recomendações; candidaturas de quem deixou de cumprir (a empresa mudou os requisitos) mantêm-se, no fim da lista da empresa. |
| **Interesses profissionais (CC04) por uma lista de áreas, até 3** | Rápido de preencher e fácil de explicar; texto livre quase repetia a semelhança S. |
| **Só um CV conta na compatibilidade** (2026-12-12) | Um orçamento de serviços web enviado no lugar do CV fazia subir a semelhança S com as vagas de informática. O serviço de IA verifica cada PDF com **duas provas, que têm de passar as duas**: *sentido* — a média dos 2 exemplos de CV mais parecidos menos a dos 2 exemplos de outros documentos (orçamento, fatura, relatório, carta…) é ≥ 0,04, com o mesmo modelo dos vetores; *sinais* — pelo menos 3 marcas de CV (contacto, perfil, formação, experiência, competências, idiomas, email, telefone). Só uma não chega: o orçamento tinha 3 sinais e uma carta de motivação tem o sentido de um CV sem nenhum sinal. Opções postas de parte: só os sinais (o orçamento passava); um classificador treinado (faltam CVs etiquetados em português — fica para quando houver CVs reais); um modelo de linguagem externo (dados pessoais saem do servidor, custo, difícil de refazer na defesa). Caso duvidoso não conta, e o estudante é avisado no perfil — sem passo extra para a coordenação. Calibrado com 2 CVs reais (margens 0,09 e 0,12) e documentos que não são CV (−0,01 a −0,21). Limitação: um CV muito fora do comum pode ser recusado; o estudante pode sempre escrever o resumo. |
| **Candidaturas fechadas também são recalculadas** (2026-12-12) | A lista da empresa mostra o valor gravado e o painel do candidato calcula na hora; com só as ativas recalculadas, uma candidatura confirmada mostrava 0,9 % na lista (gravado quando ainda faltava o ano) e 13 % no painel. Opções: mostrar sempre o valor atual (escolhida — simples e coerente); congelar no momento da decisão (obrigava a guardar também o detalhe dos critérios); mostrar os dois (confunde). A V36 recalcula as fechadas uma vez no arranque. |
| **Serviço de IA antigo não marca CVs** (2026-12-12) | Se o serviço de IA não disser se o PDF parece um CV (versão anterior), o vetor fica pendente como se a IA estivesse em baixo (o ADMIN é avisado ao fim de 30 min), em vez de marcar os CVs verdadeiros como «não parece CV» — foi o que aconteceu quando o backend arrancou com a V35 antes do serviço novo. |
| **Recálculo único no arranque** (`elegivel` por preencher) | As candidaturas anteriores à V33 passam ao modelo novo sem um passo manual; depois da primeira vez não há nada a fazer. |
| **Chave partilhada (`X-Chave-Servico`) e Python só em `127.0.0.1`** | O serviço de IA não fica exposto na rede e só o Spring o pode usar. |
| **Coluna `vetor` sem mapeamento JPA (SQL direto)** | O suporte do Hibernate a pgvector exigiria uma biblioteca extra; com SQL direto (`?::vector`) não é preciso. |

### Estágio (Fase 4)

| Decisão | Porquê |
|---|---|
| **O estágio nasce na confirmação da oferta, na mesma transação** | Ninguém tem de se lembrar de "criar o estágio"; se a criação falhar, a confirmação desfaz-se. |
| **Início e conclusão automáticos (tarefa de hora a hora)** | O estado acompanha as datas sem trabalho manual. Desde 2026-12-07, uma volta de cada minuto trata só os estágios que começam hoje, para arrancarem à hora de entrada sem esperar pela volta da hora (consulta pela data de início, quase sempre vazia). Desde 2026-12-09, uma mudança que pode acabar a preparação (preparado, orientador atribuído, horário, acompanhamento, interno criado) tenta logo o arranque depois de gravada, com as mesmas regras; uma falha fica para a volta. O início exige não haver pendências, incluindo os documentos validados. Cada estágio é tratado na sua transação: um erro não trava os outros. |
| **Início efetivo guardado à parte da data de início** | Se o estágio arrancar tarde (por pendências), os dias antes do arranque não contam como faltas. |
| **Prazo de 3 dias para registar e para corrigir** | Dá margem para fins de semana e esquecimentos, mas obriga a registar enquanto a memória está fresca. Configurável em `app.estagios`. |
| **Plano de atividades da empresa no lugar das tarefas** (2026-11-15) | As empresas têm os seus próprios planos para os estagiários: é a empresa (não o supervisor) que define as atividades e os prazos, com modelos reutilizáveis. O estagiário entrega cada atividade até às 23:59 do prazo (Luanda) e **não a altera depois** — o supervisor verifica uma entrega fixa e decide **Validar / Rejeitar** (comentário obrigatório ao rejeitar). Prazo falhado fecha como "não entregue"; só o supervisor dá novo prazo, e a entrega anterior fica no histórico. Sem plano, o estágio não começa (pendência). Substituiu as tarefas com conclusão por silêncio. |
| **Validação forte dos PDF à entrada (Apache PDFBox 3)** (2026-11-16) | Além do tipo e da assinatura `%PDF-`, todos os PDF enviados (documentos, CV, relatório, ficha, comprovativo, anexos das atividades) são abertos — só a estrutura — e recusados se estiverem danificados, protegidos por senha ou sem páginas. O tamanho é verificado antes de abrir. Medido em 102 PDF reais: 2,9 ms em média, 84 ms no máximo (com a leitura do texto das 2 primeiras páginas). O CV sem texto selecionável é aceite com o aviso `semTexto`. Um PDF válido ainda pode dar `\u0000` na extração do texto, por isso o texto do CV é também limpo de caracteres de controlo antes de gravar. |
| **Validação em lote "tudo ou nada"** | O supervisor sabe sempre o que aconteceu: ou ficaram todos validados, ou nenhum e a resposta diz quais falharam. |
| **Indicadores calculados no momento, numa classe pura (`ResumoEstagio`)** | Estão sempre atualizados, não há dados duplicados, e as contas testam-se sem base de dados. |
| **Um estágio interrompido liberta o estudante para novas candidaturas** | A candidatura fica `CONFIRMADA` no histórico, mas o estudante não fica preso a um estágio que acabou. O lugar na vaga continua ocupado. Desde 2026-11-25 (V28) a regra "um só" está no estágio (um estágio não interrompido por estudante) e não na candidatura confirmada, para que o estudante possa **aceitar outra oferta**; a resposta da candidatura diz ao estudante que o estágio foi interrompido (`estagioInterrompido`). |
| **ADMIN só lê os estágios** | As decisões ficam com quem acompanha (empresa, supervisor, orientador, coordenação). |

### Presença (Fase 5A)

Estas decisões foram tomadas em conversa com o utilizador. A especificação completa é `docs/superpowers/specs/2026-10-30-fase5-presenca-avaliacao-design.md` (D4–D9).

| # | Decisão | Alternativas consideradas | Porquê |
|---|---|---|---|
| D4 | **Entrada e saída com a hora do servidor**: o estudante carrega em "Cheguei" e "Saí" e as horas são calculadas | Horas escritas pelo estudante (como na Fase 4); entrada e saída escritas à mão | Ideia do utilizador. A hora do servidor não se manipula (mudar o relógio do telemóvel não serve de nada) e o estudante deixa de ter um campo para preencher |
| D5 | **Localização no momento dos botões**, comparada com um local e um raio definidos pela empresa | **B)** um código diário no local (QR) que o estudante tem de ler; **C)** só a validação do supervisor | Escolha do utilizador (opção A). Dificulta "confirmar a partir de casa" sem trabalho diário extra para a empresa. A opção B obrigava o supervisor a mostrar um código todos os dias e não servia para dias remotos; a C era a mais fácil de enganar |
| D6 | **Horário definido pela empresa** (entrada, saída, pausa), que a empresa ou o supervisor podem mudar; avisos `ATRASO` e `SAIDA_ANTECIPADA` com 15 min de tolerância | Só horas semanais (Fase 4) | Pedido do utilizador: é a empresa que define quando começa o dia. As horas semanais passam a ser calculadas. A mudança de horário vale para os dias seguintes, porque cada registo guarda o horário que estava em vigor na entrada |
| D7 | **Os avisos não bloqueiam nada**; quem decide é o supervisor | Recusar a entrada fora do raio | O GPS falha dentro de edifícios e há situações legítimas (uma reunião noutro local). Bloquear ia criar faltas injustas. A precisão do GPS dá uma margem ao raio (no máximo 100 m) para não acusar erros de leitura |
| D8 | **"Marcar falta"**: um registo passa a `FALTA`, definitivo | Só devolver (Fase 4) | Antes, um estudante que registasse um dia em que não esteve só podia ser devolvido, e corrigia e reenviava. Agora o supervisor fecha a questão |
| D9 | **Mínimo de 80 h**: as horas previstas são verificadas logo na preparação | Verificar só no fim | O regulamento do INSUTEC exige pelo menos 80 h. Apanhar o problema na preparação evita descobri-lo no fim do estágio |
| — | **Coordenadas só para o supervisor, a coordenação e o ADMIN**, e **só guardadas nos dias presenciais**; os outros veem só os avisos | Todos veem; guardar sempre | A localização é um dado pessoal. Quem decide a presença precisa dela; os outros só precisam de saber que houve um aviso. Num dia remoto, a localização seria a casa do estudante, e não serve para nada |
| — | **A pausa só se desconta quando o dia passa de 6 h**, tanto no horário (horas previstas) como no dia marcado | **B)** descontar sempre a pausa | Escolha do utilizador (opção A). Com a mesma regra nos dois cálculos, um horário curto (por exemplo 09:00–13:00) não gera "horas extra" falsas |
| — | **As horas de um dia marcado não se editam**, e a saída esquecida não pode ser no futuro | Permitir corrigir as horas | Sem isto, o estudante voltava a escrever as próprias horas, o que anulava a D4 |
| — | **Estágios da Fase 4 já em curso não são afetados** (sem horário nem local: sem avisos de horário nem verificação de local) | Obrigar a preparar de novo | Não interromper estágios que já estão a decorrer |

**Limitação conhecida:** quem souber pode falsificar a localização do telemóvel. A garantia final é o supervisor, que está no local.

### Avaliação (Fase 5B)

Fontes: o *Regulamento para a Disciplina de Estágio Supervisionado nos cursos do INSUTEC* (2021) e o *Modelo para avaliação de estágios pelas empresas*, ambos partilhados pelo utilizador.

| # | Decisão | Alternativas consideradas | Porquê |
|---|---|---|---|
| D1 | **A nota segue o regulamento**: critérios a) a g) do relatório, dados pelo orientador, mais h) = ficha da empresa | "Nota base automática 40 % + supervisor 30 % + relatório 30 %" (proposta antes de conhecermos o regulamento) | O art. 1.º diz que a avaliação se faz pelo relatório, e o art. 5.º põe a avaliação da empresa **dentro** dele. Uma nota fora do regulamento podia não ser aceite pela instituição. Escolha do utilizador: "seguir o regulamento e os modelos de avaliação, mas com automação" |
| D2 | **Ficha da empresa = o modelo oficial**: 8 critérios de 1 a 5 | Critérios próprios de 0 a 20 | É o documento que a instituição já usa e que as empresas conhecem |
| D3 | **A automação sugere** a assiduidade e a pontualidade a partir da presença; o supervisor aceita ou muda, e vê a prova ao lado | Nota calculada sem intervenção; ou sem sugestão | Poupa trabalho e dá prova, e a decisão continua humana, como no modelo em papel |
| D10 | **Relatório intercalar opcional, desligado por omissão** | Obrigatório | O regulamento não o prevê; fica disponível se a coordenação o quiser |
| D11 | **A ficha submetida pela conta do supervisor conta como assinada**; o frontend imprime-a | Envio de um PDF assinado e carimbado | Evita papel e envios de ficheiros; o estudante junta-a ao relatório (art. 3.º, ponto 9) |
| D12 | **Pesos iguais** nos 8 critérios por omissão, configuráveis | Pesos fixos | O regulamento não define pesos |
| D13 | **Aprovado com 10 valores ou mais** (configurável) | — | Escala angolana de 0 a 20 |
| D14 | **Fecho só pelo orientador; reabertura só pela coordenação, com motivo** | A coordenação fecha; sem reabertura | Segue o modelo de acompanhamento: o orientador avalia e a coordenação corrige erros |
| — | **80 h mínimas** (regulamento): verificadas na preparação (5A) e de novo no fecho; abaixo disso, **REPROVADO** com o motivo, mas a nota fica registada | Recusar o fecho | O orientador pode avaliar o trabalho na mesma, e a reprovação fica explicada |
| — | **A avaliação nasce no início do estágio**, não no fim | Nascer na conclusão (spec inicial) | O relatório intercalar, quando ligado, é entregue a meio do estágio. A ficha, o relatório final e a classificação continuam bloqueados até ao fim |
| — | **Prazos calculados, não guardados** (fim + 7 dias para a ficha, fim + 15 para o relatório) | Guardar datas | A data de fim pode mudar durante o estágio |
| — | **O supervisor e a empresa nunca veem a nota nem o relatório**; o estudante vê a nota só depois do fecho | Todos veem tudo | O relatório e a nota são académicos. Mostrar a nota antes do fecho criaria pressão sobre uma classificação ainda em curso |
| — | **O relatório só se substitui até começar a classificação** | Substituir até ao fecho | O orientador não deve classificar um ficheiro que muda entretanto |
| — | **Relatório até 10 MB; CV e documentos continuam até 5 MB** | Um limite único de 10 MB para tudo | Um relatório com imagens passa facilmente dos 5 MB, mas não havia razão para aceitar CV e documentos maiores. O pedido HTTP aceita até 10 MB, e cada uso tem o seu limite em `ArmazenamentoFicheiros` (413 com a mensagem do limite certo) |
| — | **Só se classifica com o relatório final entregue** | Classificar a qualquer momento | Depois da 1.ª classificação o relatório já não se substitui; classificar antes da entrega bloquearia o estudante |

### Notificações (Fase 6)

| Decisão | Alternativas consideradas | Porquê |
|---|---|---|
| **Email por SMTP pelo Brevo** (mudado do Gmail em 2026-11-05) | **Gmail com senha de aplicação** (escolha inicial: sem conta nova, cerca de 500/dia; trocado porque a senha de aplicação deu problemas ao utilizador e pode estar bloqueada em contas Google Workspace); **EmailJS** (feito para o browser: no backend obriga à API REST com chave privada, cerca de 200/mês, e prende o código ao serviço); **Resend** (sem domínio próprio só envia para o dono da conta) | Não há servidor de email próprio nem domínio. O Brevo dá 300 emails por dia no plano gratuito e só pede uma chave SMTP e um remetente confirmado. O código é SMTP padrão: a troca foi só no `.env` e na documentação |
| **Senha/link na resposta só se o email falhar** | Nunca mostrar (um email falhado obrigaria a gerar nova senha); mostrar sempre (a senha continuaria visível para quem cria a conta) | É o mais seguro sem deixar ninguém bloqueado. Por isso as credenciais saem **logo**, no pedido, para se saber o resultado |
| **Avisos na aplicação para tudo; email só para o importante** (★ no catálogo) | Tudo nos dois canais (emails a mais, gastaria o limite diário); preferências por utilizador (mais trabalho, sem pedido real) | O email fica para o que pede ação ou tem prazo: entrevista, oferta, início e fim do estágio, devoluções, nota |
| **Tempo real com SSE** | Consulta periódica a cada 60 s (mais simples, mas com atraso); WebSocket (mais pesado, bidirecional sem necessidade) | Decisão do utilizador. O SSE é HTTP normal, vem com o Spring e chega para avisos num só sentido |
| **O frontend liga o SSE com `fetch` e o token no cabeçalho** | `EventSource` com o token no URL | O token no URL ficaria nos registos do servidor e dos proxies |
| **Módulos ligados por eventos internos do Spring, ouvidos depois do commit** | Chamadas diretas ao serviço de avisos (liga todos os módulos ao de notificações; avisos de operações desfeitas; um email lento atrasaria a resposta); ler os históricos com uma tarefa agendada (atraso, anula o SSE, e nem tudo está no histórico) | Cada módulo só anuncia o que aconteceu e não sabe nada de avisos. Uma operação desfeita não gera aviso, e uma falha nos avisos nunca estraga a operação |
| **Eventos curtos (só ids)**; o ouvinte lê o resto numa transação nova | Eventos com os textos já montados | O histórico do estágio e o da avaliação já eram pontos centrais: publicar um evento por linha de histórico cobre quase tudo sem mexer em vinte métodos |
| **O ouvinte apanha os erros fora da sua transação** | `@Transactional` no próprio ouvinte | Um erro dentro de um ouvinte transacional chegaria ao pedido original como 500, depois de os dados já estarem gravados |
| **Fila de email na base** (`email_estado`), tratada de 30 em 30 s, 3 tentativas (novas tentativas após 1 e 5 min) | Envio assíncrono em memória (`@Async`) | A fila sobrevive a um reinício e fica registado o que falhou (útil para as métricas da Fase 7) |
| **Ligações SSE em memória** (até 5 por utilizador, 30 min, ping de 25 s) | Canal partilhado (por exemplo `LISTEN/NOTIFY` do PostgreSQL) | Há uma só instância do backend. A limitação está no [07](07-estado-e-proximas-fases.md) |
| **Avisos lidos apagados ao fim de 90 dias** | Guardar para sempre | Limita os dados guardados; os não lidos ficam sempre |
| **A verificação de saúde do email está desligada** (`management.health.mail.enabled=false`) | Deixá-la ligada | Cada `/actuator/health` tentaria ligar ao servidor de email; com o email desligado a saúde ficaria `DOWN` |

### Área do ADMIN (2026-11-04)

| Decisão | Alternativas consideradas | Porquê |
|---|---|---|
| **Repor a senha de outro ADMIN = link de redefinição por email**, uso único, 24 h, só o hash guardado; a senha antiga vale até o link ser usado | Senha temporária como nas outras contas (com o email desligado, quem repõe ficaria a saber a senha e podia entrar como o outro); só com o email ligado mas com senha temporária; nunca permitir | Proposta do utilizador. Quem repõe nunca vê senha nem link. Sem email, o pedido é recusado (422), porque o link nunca pode aparecer a quem o pede |
| **Falha do email ao pedir o link = a transação é desfeita** (o link novo não fica, os anteriores continuam válidos) | Anular os anteriores mesmo assim | Não deixa o dono sem um link que talvez já tenha recebido |
| **Criar ADMIN** pela API (`POST /api/usuarios/admin`), com senha temporária como as outras contas de gestão | Só pelo `.env` (só cria o primeiro) | O INSUTEC precisa de mais do que um administrador; o painel avisa quando só há um |
| **Painel numa só rota** (`/api/painel/admin`) com uma consulta agregada por tabela | O frontend juntar 6+ rotas existentes | Uma chamada por visita e métricas que não existiam (bloqueios agora, emails falhados) |
| **Séries por dias de Luanda** (`generate_series` em SQL) | Dias UTC | Um registo às 23:30 UTC é de madrugada em Luanda: conta no dia seguinte |
| **Séries de empresas por aprovar e de contas ativas são aproximações** | Guardar histórico diário | Não há histórico de aprovações nem de ativações; para uma tendência chega |
| **Bloqueios e último acesso por lote** (uma consulta por página de contas) | Uma consulta por conta | Sem N+1 |
| **Testes do painel e da corrida numa base temporária vazia** (`apoio/BaseTemporaria`) com relógio fixo | Contra a base de desenvolvimento | Números exatos e nenhum risco de desativar o ADMIN real durante um teste |

### Edição de dados e atributos novos (2026-11-21)

| Decisão | Porquê |
|---|---|
| **Quem gere uma pessoa corrige os dados dela; cada pessoa mantém os seus não críticos** (empresa → supervisores; coordenação → orientadores e estudantes; ADMIN → empresas, coordenação, ADMIN) | Pedido do utilizador: "a empresa precisa ser capaz de alterar os dados do supervisor, não apenas criá-los". Rotas explícitas por papel; com a recusa de campos desconhecidos, nenhuma rota aceita um campo crítico que não seja seu. |
| **Só atributos com uso real** (telefone; estudante: BI, emergência, turma, turno; supervisor: departamento, formação; orientador: área; empresa: representante, website) | Escolhidos pelo utilizador; ficaram de fora data de nascimento, morada completa, grau académico, gabinete, dimensão da empresa. |
| **O email de entrada só muda por confirmação com link** (com a marca "crítico" no ecrã) | Decisão do utilizador. Até confirmar, vale o antigo, que recebe um aviso. |
| **O n.º de estudante é fixo** | É o identificador de entrada e aparece nos documentos (decisão do utilizador). |
| **O BI só a coordenação e o ADMIN; a emergência só a quem participa num estágio ativo** | Dados sensíveis. |

### Plano só depois da formalização (2026-11-20)

| Decisão | Porquê |
|---|---|
| **O candidato não vê o Plano Base; o estagiário só vê o plano depois de formalizado** | Decisão do utilizador: "em ambientes reais um candidato a estágio só tem acesso ao plano de estágio e às atividades quando já está oficializado como estagiário da empresa". O Plano Base continua escolhido na vaga, mas só para ser aplicado sozinho ao estágio. Trocá-lo deixou de ser alteração crítica, porque ninguém de fora o vê. |
| **Campos retirados são removidos de facto (V22) e não escondidos** | Decisão do utilizador ("só ocultar não é uma boa prática"): a descrição do Plano Base saiu da base, do código e da API. |
| **Pedidos JSON com campos desconhecidos são recusados (400 `O campo «X» não existe neste pedido.`)**, em todas as rotas (`fail-on-unknown-properties`) | Um cliente que envie um campo que deixou de existir (ou com um erro de escrita) falha logo e de forma visível, em vez de ver os dados ignorados em silêncio. |

### Plano de atividades ajustado ao documento de estruturação (2026-11-16)

| Decisão | Alternativas consideradas | Porquê |
|---|---|---|
| **Ajustar o plano da V19 em vez de o refazer** (colunas e tabelas novas na V21; códigos de estado mantidos, etiquetas novas) | Novo modelo de dados | Pedido do utilizador ("sem alterações bruscas"); nada do que existe deixa de funcionar |
| **Entrega e validação por atividade; as tarefas são passos que o estagiário marca** | Cada tarefa entregue e validada (fluxo 7.2 à letra) | Não multiplica o trabalho do supervisor; a "tarefa" do 7.2 corresponde à nossa atividade |
| **O supervisor detalha as tarefas e ajusta datas, orientações e responsável** | Só acompanhar e validar (regra anterior) | É o que o documento define para depois da seleção; criar e cancelar atividades continua com a empresa |
| **Plano formalizado quando o estágio começa; daí em diante qualquer alteração pede justificação** | Só o cancelamento pedir motivo | Rastreabilidade (autor, data, justificação) exigida pelo documento |
| **"Pedir correções" com nova versão; a versão anterior nunca muda** | Deixar o estagiário editar a entrega | Respeita "a entrega não se altera" e o fluxo do documento |
| **Plano Base na vaga, visível antes da candidatura; mudar o que o candidato vê é alteração crítica** (confirmação, registo, um aviso por vaga por dia) | Mostrar só depois da seleção | Transparência para os candidatos sem alterações silenciosas |
| **Plano Base aplicado sozinho quando o estágio recebe as datas pela primeira vez**, só se ainda não houver atividades | Aplicar ao criar o estágio | Sem datas não há prazos; nunca substitui trabalho feito à mão |
| **Estágios já em curso na V21 ficam formalizados na data de início** | Deixar sem formalização | Sem isso, esses planos mudariam sem rasto |
| **"Pendente", "Concluída", "Atrasada"… só como etiquetas** | Renomear os códigos | Os códigos estão em avisos, filtros e dados de demonstração |
| **A IA não participa no plano** | Sugerir ou avaliar entregas | Validação é sempre humana (documento, secção 7) |

### Alertas de falhas para o ADMIN (2026-11-16)

| Decisão | Alternativas consideradas | Porquê |
|---|---|---|
| **Tabela `falha_sistema` com uma linha por falha em aberto** (índice único parcial em tipo + chave; repetições sobem o contador) | Uma linha por ocorrência; só log | Uma falha que se repete a cada 10 s não enche a tabela nem a página; o ADMIN vê quantas vezes |
| **Registo numa transação própria que nunca lança** | Na transação de quem falhou | A operação que falhou é desfeita, e o registo da falha tem de ficar; um erro ao registar não pode parar a tarefa |
| **Aviso no máximo um por tipo por hora** (sino + email) | Um por falha; resumo diário | Avisa logo sem inundar a caixa de correio |
| **Falhas de email só no sino; o aviso de falha cujo email falha não cria outra falha** | Email também | O email que avisa do email partido falharia e geraria um ciclo |
| **IA em baixo só conta ao fim de 30 min seguidos; resolve-se sozinha** (também na primeira volta depois de um reinício) | Avisar à primeira falha | Uma reinicialização do serviço Python não deve acordar o ADMIN |
| **Descrição com o id nos estágios, atividades e emails**; com o nome nos vetores | Consultar o nome em todos | Os jobs só têm o id; nos vetores o processador já carrega a entidade |
| **Resolvidas apagadas ao fim de 90 dias**; a página mostra as dos últimos 30 | Guardar para sempre | Igual à retenção dos avisos lidos |

### Estatísticas do ano letivo (Fase 7 A, 2026-11-10)

| Decisão | Alternativas consideradas | Porquê |
|---|---|---|
| **Calcular no momento, pelas datas do ano letivo** (dias de Luanda) | Fotografia guardada no fim de cada ano; `ano_letivo_id` em candidaturas e estágios | Sem migração e serve logo o ano em curso e os anteriores. Custo: mudar as datas de um ano muda os números |
| **Taxa de colocação sobre quem procurou estágio** (candidatura ou pedido externo) | Sobre os aptos; sobre todos os estudantes do curso | A aptidão não fica guardada no tempo; todos os estudantes misturam anos curriculares que ainda não fazem estágio |
| **Colocado = procurou no período e confirmou no período** | Contar qualquer estágio do estudante | Cada ano mede a sua procura; uma candidatura de julho com estágio em agosto conta como "procurou sem colocação" nesse ano |
| **Funil pelo histórico e pelo estado atual**, cada nível com os seguintes | Só o estado atual; só o histórico | O estado atual perde as que avançaram e voltaram atrás; só o histórico falha em dados antigos sem histórico completo |
| **Uma rota, uma consulta por bloco** (`JdbcTemplate`, como o painel do ADMIN) | Uma rota por bloco | Uma chamada por visita; a comparação com outro ano é outra chamada à mesma rota |

### Documentos e ficheiros

| Decisão | Porquê |
|---|---|
| **Ficheiros no disco (`STORAGE_DIR`) e só os metadados na base** | PDFs na base de dados tornam-na pesada e lenta nas cópias de segurança. No disco, a base guarda o nome, o tamanho, o hash SHA-256 e o caminho. |
| **Nome no disco gerado (`<pasta>/<ano>/<uuid>.pdf`), nunca o nome enviado** | Impede ataques com nomes como `../../etc/passwd` e colisões entre ficheiros com o mesmo nome. O nome original fica só nos metadados, para o download. |
| **Disco sincronizado com a transação** | Se a gravação na base falhar, o ficheiro novo é apagado. Um ficheiro substituído só sai do disco **depois** do commit. Assim, base e disco nunca ficam desencontrados. |
| **Só PDF: confirma o tipo declarado e os primeiros bytes (`%PDF-`)** | A extensão e o tipo declarado podem ser falsificados; a assinatura no conteúdo confirma que é mesmo um PDF. |
| **Limite de 5 MB por ficheiro (pedido até 6 MB)** | Chega para declarações e CVs e protege o disco. Acima disso a resposta é 413 com mensagem clara. |
| **A coordenação valida os documentos manualmente; a IA fica preparada mas desligada** | A IA não garante a autenticidade de um documento. A tabela já tem os campos `verificacao_auto_*` e `permite_validacao_automatica` para uma pré-verificação futura; as rejeições serão sempre humanas. |
| **Candidatar exige obrigatórios entregues; iniciar estágio exige obrigatórios validados** | Evita que a validação da coordenação atrase as candidaturas. A validação só bloqueia mais tarde, no início do estágio (Fase 4). |
| **Validar/rejeitar exige o `ficheiroId` que a coordenação abriu** | Se o estudante trocar o ficheiro enquanto a coordenação o está a ver, a validação não se aplica ao ficheiro novo, que ninguém viu. |
| **Controlo de versão otimista no documento (`versao`, migration V6)** | Se um reenvio do estudante e uma validação acontecerem ao mesmo tempo, o segundo falha com 409 em vez de se sobrepor em silêncio. |
| **Documento validado não pode ser substituído nem apagado pelo estudante** | Evita trocar o ficheiro depois de aprovado. Para corrigir, a coordenação rejeita-o primeiro (reabre-o). |

### Documentos institucionais e painel (Fase 3)

- **Declarações do INSUTEC enviadas pelo estudante, sem validação:** a declaração de frequência e a declaração com notas são enviadas pelo estudante e ficam logo entregues; a empresa vê-as com o rótulo "Emitido pelo INSUTEC". Porquê: validar um documento que a própria instituição emitiu era trabalho repetido, e pôr a coordenação a carregá-lo (com confirmação do estudante) acrescentava passos sem ganho claro. (Decisão de 2026-11-01; substituiu a do carregamento pela coordenação, que não chegou ao `main`.)
- **Validação configurável por tipo:** o BI (do estudante) conta como entregue sem validação; só a carta de recomendação passa pela fila. Porquê: a fila fica com o que precisa mesmo de ser visto.
- **Calendário do ano letivo informativo:** as etapas servem o painel; ainda não bloqueiam ações.
- **Painel num só pedido com consultas agregadas:** nada de um pedido por estudante; um teste de integração corre cada consulta na base real.
- **Cada número do painel abre a lista que contou (2026-12-20):** pedido do utilizador. Os filtros das listas usam as mesmas regras das contagens: os aptos saem da mesma condição SQL (`ConsultasPainel.APTO`, partilhada pela contagem e pela lista), e as candidaturas recebem as datas do ano letivo (`de`, `ate`), porque o painel só conta as submetidas no ano. Para as candidaturas criou-se uma página de consulta na coordenação (opção escolhida em vez de abrir a lista de estudantes ou deixar o número sem ligação). O número «Estágios» de cada curso passou a contar **todos** os estágios não interrompidos criados no ano letivo (antes só os que vinham de candidaturas, o que deixava de fora os internos e os externos e não batia com a lista), com a divisão por tipo por baixo (em empresas, internos, externos), cada parte também clicável — decisão do utilizador. A data que conta é a de criação do estágio, a única que os três tipos têm. Em ecrãs estreitos a divisão esconde-se, como as colunas Estudantes e Aptos.

- **Painel E4 (2026-12-21):** taxa de colocação = estudantes ativos com estágio no ano ÷ estudantes ativos (com curso); a frase de resumo sai de regras fixas (sem IA), no máximo 2; a meta é do ano letivo e o limite de estagiários é da instituição. Porquê: o utilizador escolheu a taxa sobre todos os estudantes, e as regras fixas dão sempre o mesmo texto para os mesmos números.
- **Percurso dos estudantes (2026-12-21):** o ano letivo deixou de ter as etapas Preparação, Estágios e Relatórios e avaliação (V38). Porquê: cada empresa marca as datas do seu estágio, e a barra do calendário dizia «Candidaturas» com estágios já a decorrer e concluídos. O painel mostra onde está cada estudante, calculado pelos dados; o calendário guarda só os prazos comuns (Registo, Candidaturas como referência — as empresas recebem estudantes todo o ano — e «Notas fechadas até»). **Estudantes do ano:** quem tem o estágio concluído num ano anterior sai do painel do ano (barra, taxa e listas); um estágio confirmado antes do início do ano que ainda está em preparação ou em curso conta neste ano (decisão do utilizador, 2026-12-21).

### Estágio interno (2026-11-23)

| Decisão | Porquê |
|---|---|
| **Marca `interno` no estágio, ao lado de `externo`**, e uma regra única `Estagio.isOrientadorAcompanha()` (externo ou interno) | As listas e as estatísticas distinguem os três tipos; os sítios onde «o orientador faz o papel do supervisor» mudam num só lugar. |
| **Plano do curso em tabelas próprias** (`plano_curso*`), copiado para o estágio ao criar | Os modelos de plano são da empresa; misturar donos obrigava a exceções nas permissões. Mudar o plano do curso não mexe em estágios já criados. |
| **Empresa `INTERNA` da instituição** em vez de estágio sem empresa | `empresa_id` é obrigatório e a ficha oficial precisa de nome, tipo e localidade; a empresa fica fora de todas as listas e não é alterada pela ficha. |
| **Prazos calculados pelas horas** (`atividade.prazo_calculado`), recalculados sem reescrever o passado | A coordenação não escreve datas; mudanças de horário e feriados acompanham, mas um prazo mudado à mão nunca é tocado. |

### Histórico do ADMIN (Fase 7 B, 2026-11-24)

| Decisão | Porquê |
|---|---|
| **Mês corrente calculado no momento; meses fechados guardados em `historico_mes`** (V27) no dia 1 e ao arrancar | Os registos de acessos (180 dias) e os avisos lidos (90 dias) apagam-se; só calcular no momento deixava os gráficos de 12/24 meses vazios. Contar cada acontecimento no momento obrigava a mexer no login, nos emails, nas empresas e nas contas. |
| **Meses antigos calculados uma vez; o que já se apagou fica `null` ("Sem dados")**, nunca 0 | Um 0 diria que não houve falhas nem emails, o que é falso. |
| **Só meses** (6, 12 ou 24) | A maquete é mensal; 24 meses em semanas não se leem. |
| **Cada conta conta uma vez** (estudante → empresa/supervisor → outras) | As barras empilhadas somam o total de contas novas. |
| **Falhas de login com a mesma definição do Painel "Hoje"** | Os dois separadores mostram números coerentes. |

### Relatórios (passo 1, 2026-12-04)

| Decisão | Porquê |
|---|---|
| **PDF gerado no servidor a partir de XHTML (OpenHTMLtoPDF + PDFBox)** | O mesmo gerador serve a descarga e, no passo 2, o anexo do email semanal; o aspeto não depende do navegador. |
| **Excel com FastExcel** (uma folha por secção, números como valores) | Leve, sem o peso do Apache POI; quem recebe pode filtrar e somar. |
| **Letras Public Sans e Source Serif 4 embutidas** (OFL) | As da aplicação; o documento parece da mesma casa e não depende das letras instaladas. |
| **Aspeto formal**: referência, identificação, síntese em texto corrido, numeração de páginas, cabeçalhos de tabela na cor do papel | O utilizador recusou o primeiro desenho por parecer genérico; o documento circula fora da aplicação. |
| **Assiduidade abaixo de 85 %** como observação | O mesmo limite do acompanhamento (`AcompanhamentoService`), para os números baterem certo. |
| **`vaga.encerrada_em`** (V29) | Contar as vagas encerradas num período; `atualizado_em` muda com qualquer edição. |
| **Período até 366 dias e nunca depois de hoje** | Um relatório de futuro não tem dados; um período maior é lento e ilegível. |
| **Envio semanal como aviso da fila de emails** (`RELATORIO_SEMANAL`; passo 2) | Herda as tentativas, o registo de falhas e o sino; a fila ganhou anexos e um ponto de extensão (`EmailEspecial`) para montar o email no momento do envio. |
| **PDF gerado no envio, não guardado** | Não há ficheiros a limpar; a referência do aviso (`relatorio-semanal:<empresa>:<segunda>`) basta para o refazer. |
| **De hora a hora à segunda, 07:00–23:00, com índice único** (V30) | Um servidor em baixo às 07:00 ainda envia nesse dia, e nunca duas vezes. O cron fica no valor por omissão da anotação. |
| **Só com processos a decorrer** | Pedido do utilizador: um relatório vazio todas as semanas seria ruído. |
| **Relatórios da coordenação numa rota única** `/coordenacao/{tipo}` (passo 3a) | O ano letivo, o curso, o nome do ficheiro e o registo de acessos resolvem-se num só sítio; cada relatório é um componente (`DocumentoCoordenacao`). |
| **`relatorios/` por camadas**: `controller/`, `service/`, `repository/`, `documento/`, `modelo/`, `dto/` (refatoração depois do passo 3b) | Pedido do utilizador: o SQL só nos repositórios (`@Repository` com `JdbcTemplate`, como `FalhasRepositorio` e `HistoricoMesRepository`), as regras e as contas nos serviços (`Relatorio…Service`, prefixo para não chocar com `DocumentacaoService`), o desenho do documento em `documento/`. Fica `JdbcTemplate` e não JPA: as consultas juntam tabelas de vários módulos e só leem. |
| **Geral, Estudantes e Orientadores são de um mês** (`?mes=AAAA-MM`, passo 3c) | Decisão do utilizador: como na pré-visualização, um mês comparado com o anterior e com o acumulado do ano; a referência leva o mês do relatório. Geral e Estudantes só em PDF (spec, secção 9). |
| **Carta de estágio: assina o coordenador do curso com conta própria** (opção B, provisória) | Decisão do utilizador (2026-12-06): ninguém aplica a assinatura de outra pessoa; dois passos (triagem pela Coordenação de Estágios, assinatura com um clique) com avisos. A opção A (signatários sem conta) fica documentada no PDF da spec. |
| **Autenticidade em camadas:** imagens + código/QR com verificação pública + selo PAdES opcional | O QR funciona já, sem certificado; o selo liga-se só com um certificado da instituição (variáveis de ambiente), sem mudar mais nada. |
| **QR com ZXing; selo com BouncyCastle (bcpkix)** | ZXing é pequeno e só gera o QR; o PDFBox já existente assina com um CMS do BouncyCastle. |
| **O PDF da carta fica guardado** (ao contrário dos relatórios) | É um documento oficial: o que se verifica tem de ser o que foi entregue. |
| **Coordenador de curso só consulta** | Decisão do utilizador: leituras próprias filtradas pelos seus cursos e a regra central de leitura dos estágios; nenhuma escrita. |
| **Prioridade Alta das pendências da coordenação:** mais de 3 dias (documentos, pedidos de interrupção e de estágio externo), mais de 7 dias (relatórios finais por classificar), estágio sem orientador já em curso | Os limites da spec (secção 9) para pendências semelhantes; os relatórios finais têm mais folga, como na pré-visualização ("um há mais de sete dias"). |
| **Estudantes que requerem acompanhamento:** assiduidade abaixo de 85 %, atividades fora do prazo, documentos rejeitados, interrupção no período, 60 dias sem candidatura depois do início dos alertas, duas ofertas recusadas | Os limites da spec (secção 9), com 85 % em vez de 75 % para bater com o acompanhamento e o relatório da empresa. |
| **Só a coordenação; o ADMIN fica de fora** | Desenho aprovado: os relatórios académicos são da coordenação. |
| **Mapa: estudantes com estágio no ano mais os ativos ainda não aprovados** | Quem já foi aprovado noutro ano não precisa de estágio; uma conta desativada só aparece se teve estágio no ano. |
| **Taxa: a evolução usa as contas da pauta de cada ano** (passo 3b) | Avaliados, aprovados e média são os mesmos números da pauta de cada um dos até três anos anteriores; não há segunda regra a manter. |
| **Horas exigidas: 80, ou o plano do curso no interno** (passo 3b) | O regulamento pede 80 h; no estágio interno o plano do curso pode pedir mais. As cumpridas são as da avaliação fechada; antes disso as do diário (ou as declaradas no externo já terminado). |
| **Documentação: a mesma população do mapa** (passo 3b) | O D reutiliza o estágio que o mapa escolhe (`LinhaMapa.estagioId`), para o plano e o relatório final serem os do mesmo estágio. |
| **Declaração de Orientação numa rota própria, só PDF** (passo 3b) | É sobre um professor, não sobre um curso; é um documento para assinar, não uma tabela de dados. |
| **Pauta só com estágios terminados; ficha × 4** | Os em curso não têm nota; a ficha (1–5) passa a 0–20 como no critério h) da nota final. |
| **Alerta de sem estágio só depois do fim das Candidaturas** | Antes disso é normal não ter estágio; sem a etapa, conta desde o início do ano. Até 2026-12-21 contava desde o início da Preparação, etapa que a V38 retirou. |
| **Mapa em A4 deitado** | Oito colunas não cabem ao alto sem cortar nomes. |
| **Atividade sem objetivo; responsável só no estágio** (V32, 2026-12-09) | O objetivo de cada atividade repetia «o que deve ficar feito» e já ninguém o preenchia. O Plano Base é um modelo e não sabe quem vai acompanhar; esse nome só se conhece no estágio, onde o supervisor o define em «Ajustar». Apagar as colunas evita dados que ninguém vê nem corrige. |

### Regras de formato dos campos (2026-12-13)

Entrava lixo sem controlo (ex.: contacto de emergência «Aghahwhwhwbwbwbwbb», turma «#@€@%@^»). As regras ficam numa só
classe, `shared/validacao/Regras`, usadas com `@Pattern` nos DTOs; o frontend repete-as com as mesmas mensagens.

| Campo | Regra |
|---|---|
| Nome de pessoa (estudante, orientador, supervisor, coordenador de curso, conta da coordenação, contacto de emergência, representante da empresa, responsável de estágio externo) | Nome e apelido; só letras, espaços, hífen e apóstrofo |
| Email (criação de contas e pedidos de mudança) | Começa por uma letra |
| Telefone | 9 algarismos começados por 9 ou 2 (+244 opcional); também no registo da empresa |
| Turma | Letras, algarismos, espaço e hífen |
| Localização do estudante | Letras, espaços, vírgula e hífen; pelo menos 4 letras |
| Resumo | Pelo menos 30 caracteres, se preenchido |
| N.º de estudante | Começa por letra, tem algarismos (ex.: EISI26001) |
| Nome de competência | Começa por letra; letras, algarismos, espaços e `+ # . - /` |
| Cargo, setor de atividade, parentesco, departamento, formação, área de especialidade | Começa por letra; só letras, espaços e `- , . / & '`; sem algarismos; pelo menos 2 letras (aceita «TI», «RH») |

Nomes de empresas não mudam. As regras valem daqui para a frente: um registo antigo inválido só tem de ser corrigido
quando volta a ser gravado (o perfil do estudante grava-se inteiro, por isso um resumo antigo curto aparece como erro
mesmo ao mudar só as competências). Regras de formato não apanham palavras reais fora do sítio nem invenções bem formadas.

### Organização do código

| Decisão | Porquê |
|---|---|
| **Organização por módulo de negócio** (`estudantes/`, `empresas/`…), cada um com `controller/dto/entity/repository/service` | Tudo o que diz respeito a um assunto está junto. Facilita encontrar código e, se um dia for preciso, separar um módulo. |
| **Regras de negócio nos *services*, controllers finos** | O controller só recebe o pedido, valida o formato e chama o serviço. As regras ficam num sítio só e podem ser testadas sem servidor. |
| **Erros por exceções próprias convertidas num formato único `{"mensagem": "..."}`** | O frontend trata todos os erros da mesma forma e as mensagens já vêm em português, prontas a mostrar. |
| **Componentes partilhados em `shared/`** (`UsuarioAtual`, `ArmazenamentoFicheiros`, `GeradorSenhaTemporaria`) | Evitam repetir em cada módulo o código de "quem está autenticado" e de "guardar um ficheiro". |
