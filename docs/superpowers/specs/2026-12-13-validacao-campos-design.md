# Validação de campos mais rigorosa (2026-12-13)

## Porquê
Entra lixo sem controlo. Exemplo real: o estudante Fernando Vunge (n.º «1234») tem contacto de emergência
«Aghahwhwhwbwbwbwbb», turma «#@€@%@^», localização «LDA» e resumo «hvh». Há também contas como «Carlos Junior 123»
e emails como «1223@ao».

## Regras (aprovadas pelo utilizador)
| Campo | Regra | Mensagem |
|---|---|---|
| Nome de pessoa (estudante, orientador, supervisor, coordenador de curso, conta da coordenação, contacto de emergência, responsável de estágio externo) | Nome e apelido (≥ 2 palavras). Só letras (com acentos), espaços, hífen e apóstrofo. | «Escreva o nome e o apelido, só com letras (pode usar hífen e apóstrofo).» |
| Email (todos os formulários) | Formato válido e o primeiro carácter é uma letra. | «O email tem de começar por uma letra.» |
| Telefone | 9 algarismos começados por 9 ou 2. «+244» fixo à esquerda. O campo só aceita algarismos (até 9). Continua a ser gravado como «+244 923 456 789». Passa a valer também no registo da empresa. | a atual |
| Turma (opcional) | Só letras, algarismos, espaço e hífen (ex.: «EISI-4A»). | «A turma só pode ter letras, algarismos e hífen (ex.: EISI-4A).» |
| Localização (opcional) | Só letras, espaços, vírgula e hífen; pelo menos 4 letras. | «Indique a localidade só com letras (ex.: Luanda, Talatona).» |
| Resumo (opcional) | Se preenchido, pelo menos 30 caracteres. | «O resumo deve ter pelo menos 30 caracteres.» |
| N.º de estudante | Começa por letra; só letras e algarismos; tem pelo menos um algarismo (ex.: EISI26001). | «O n.º de estudante começa por letras e tem algarismos (ex.: EISI26001).» |
| Nome de competência | Começa por letra; letras, algarismos, espaços e + # . - / (C++, C#, Node.js). | «O nome da competência começa por uma letra (ex.: Excel, C++, Node.js).» |

Nomes de empresas ficam como estão.

## Decisões
- Valida-se no formulário (aviso no próprio campo) e no servidor (as mesmas regras e mensagens).
- Só daqui para a frente: os dados antigos ficam; quem gravar de novo um registo inválido tem de o corrigir.
- Limite assumido: regras de formato não apanham palavras reais fora do sítio («SONHADOR» como competência) nem
  invenções bem formadas («Hvhvh Bbbb»).

## Abordagem
Backend: expressões regulares numa só classe (`shared/validacao/Regras`), usadas com `@Pattern` nos DTOs; o telefone
mantém `@TelefoneValido`. Frontend: as mesmas regras em `shared/validacao/contacto.ts` e um campo de telefone
partilhado com «+244» fixo. Alternativa rejeitada: validar só no frontend (o servidor continuaria a aceitar lixo).
