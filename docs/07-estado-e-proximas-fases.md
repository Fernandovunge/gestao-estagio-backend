# 7. Estado, limitações e próximas fases

## 7.1 Estado atual (2026-10-27)

| Fase | Estado | Entregue |
|---|---|---|
| 0 — Estabilizar | ✅ | Fluxo de empresas/vagas corrigido; configuração por `.env`; Flyway protegido contra apagar a base |
| 1 — Contas e perfis | ✅ | Migrations V9 e V10; orientadores, supervisores, cursos, perfil do estudante, competências, CV, documentos com validação, `/api/me`, gestão central de contas; 111 testes unitários; e2e `scripts/e2e-fase1.sh` |
| 2 — Candidaturas | ✅ | Migration V12; candidatura com triagem, entrevista, oferta com prazo, confirmação; retiradas, vaga preenchida e expiração automáticas; histórico; documentos visíveis para a empresa; 210 testes unitários; e2e `scripts/e2e-fase2.sh` |

## 7.2 Limitações conhecidas

Comportamentos atuais que convém conhecer ao testar. Alguns foram adiados de propósito; outros são pequenas
inconsistências a corrigir numa fase próxima.

### Adiados de propósito

| Limitação | Efeito hoje | Quando se resolve |
|---|---|---|
| Sem envio de email | Senhas temporárias e links de convite aparecem **só na resposta da API**; quem cria a conta tem de os entregar | Fase 6 |
| Âmbito por instituição em algumas rotas de estudantes | `GET /api/estudantes`, `/{id}`, `/{id}/perfil`, `/{id}/cv` e `/{id}/documentos` não filtram pela instituição de quem pede. Com uma só instituição (INSUTEC) não tem efeito prático | Quando houver mais de uma instituição |
| Verificação automática (IA) de documentos | Os campos `verificacao_auto_*` e `permiteValidacaoAutomatica` existem, mas estão sempre vazios / `false` | Depois da Fase 3 |
| Motivo de rejeição | Ao validar um documento rejeitado e reaberto, o motivo anterior é limpo; não há histórico de decisões | A decidir |
| Vagas sem competências estruturadas | A vaga tem `requisitos` em texto livre | Fase 3 (reutiliza o catálogo de competências) |
| Notificações das candidaturas | Entrevista marcada, oferta aprovada, prazo e expiração aparecem só na candidatura (`GET /api/candidaturas/minhas`); o histórico já guarda os acontecimentos | Fase 6 |
| Desativar uma empresa ou um estudante | As candidaturas em curso não mudam automaticamente | A decidir |
| Estado `CANCELADA` da vaga | Existe na base, mas não há rota para cancelar | A decidir |

### Pequenas inconsistências observadas

Nenhuma registada neste momento. As seis anteriores foram corrigidas (ver histórico no [README](README.md)).

## 7.3 Próximas fases

| Fase | O que vai trazer | Decisões em aberto |
|---|---|---|
| 3 — IA | Serviço Python (FastAPI + sentence-transformers): embeddings de perfis e vagas no pgvector, percentagem de compatibilidade (campo `candidatura.compatibilidade` já existe), recomendações de vagas | Como o Java comunica com o serviço Python |
| 4 — Estágio | Associação estudante + vaga + supervisor + orientador a partir de uma candidatura **CONFIRMADA**; registo de atividades diárias validadas pelo supervisor. Início exige `documentosValidados`. | — |
| 5 — Avaliações | Nota base calculada automaticamente a partir das atividades e relatórios; o orientador valida e dá parecer | — |
| 6 — Notificações | Notificações na aplicação e por email (senhas, convites, decisões) | Fornecedor de email: EmailJS, Brevo, Resend ou Gmail SMTP |
| 7 — Métricas | Dashboards para a coordenação e para o ADMIN | — |

Ao concluir cada fase, atualizar esta página e o histórico em [README.md](README.md#histórico-de-alterações).
