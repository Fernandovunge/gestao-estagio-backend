package com.insutec.gestao_estagios.notificacao.entity;

/** Catálogo dos avisos (spec da Fase 6, Parte 2). email = também vai por email. */
public enum TipoNotificacao {
    // Candidaturas
    CANDIDATURA_NOVA(false),
    ENTREVISTA_MARCADA(true),
    OFERTA_RECEBIDA(true),
    OFERTA_A_EXPIRAR(true),
    OFERTA_EXPIRADA(false),
    CANDIDATURA_NAO_SELECIONADA(false),
    OFERTA_RESPONDIDA(false),
    /** Fase 4 C: alteração crítica de uma vaga com candidaturas ativas. */
    VAGA_ALTERADA(true),

    // Documentos e empresas
    DOCUMENTO_REJEITADO(true),
    /** A coordenação passou a pedir um documento obrigatório (email só a quem tem o estágio em preparação). */
    DOCUMENTO_PEDIDO(true),
    DOCUMENTO_VALIDADO(false),
    EMPRESA_REGISTADA(false),

    // Estágio
    ESTAGIO_INICIADO(true),
    ORIENTADOR_ATRIBUIDO(false),
    SUPERVISOR_ATRIBUIDO(false),
    ESTAGIO_ALTERADO(false),
    /** A coordenação criou um estágio interno para o estudante (spec 2026-11-23). */
    ESTAGIO_INTERNO(true),
    REGISTO_DEVOLVIDO(true),
    PLANO_ALTERADO(false),
    ATIVIDADE_PRAZO(true),
    ATIVIDADE_SUBMETIDA(false),
    ATIVIDADE_DECIDIDA(true),
    ATIVIDADE_NAO_ENTREGUE(false),
    ATIVIDADE_NOVO_PRAZO(true),
    /** O supervisor pediu correções; o estagiário envia uma nova versão (spec 2026-11-16). */
    ATIVIDADE_CORRECAO(true),
    FALTA_MARCADA(false),
    INTERRUPCAO_PEDIDA(false),
    INTERRUPCAO_RESPONDIDA(false),
    ESTAGIO_INTERROMPIDO(true),
    ESTAGIO_CONCLUIDO(true),

    // Avaliação e estágio externo
    FICHA_SUBMETIDA(false),
    RELATORIO_ENTREGUE(false),
    RELATORIO_COMENTADO(false),
    NOTA_FECHADA(true),
    EXTERNO_PEDIDO(false),
    EXTERNO_RESPONDIDO(true),
    /** Estágio externo já concluído aprovado: o orientador tem o relatório para avaliar (spec 2026-11-21). */
    EXTERNO_PARA_AVALIAR(true),
    /** O orientador devolveu o relatório de um estágio concluído (ficha em falta ou ilegível). */
    RELATORIO_DEVOLVIDO(true),
    /** O estudante enviou o relatório corrigido depois de uma devolução. */
    RELATORIO_REENVIADO(true),

    // Relatórios
    /** Relatório semanal da empresa, com o PDF anexo (relatórios, passo 2). */
    RELATORIO_SEMANAL(true),

    // Carta de estágio (spec 2026-12-06)
    CARTA_PEDIDA(false),
    CARTA_EM_ASSINATURA(false),
    CARTA_PARA_ASSINAR(true),
    CARTA_RECUSADA(true),
    CARTA_DEVOLVIDA(false),
    /** O email leva a carta em anexo (EmailCartaEmitida). */
    CARTA_EMITIDA(true),
    CARTA_ANULADA(true),

    // Sistema
    /** Uma tarefa em segundo plano falhou (para os ADMIN; no máximo um por tipo de falha por hora). */
    FALHA_SISTEMA(true),
    /** O email de entrada mudou depois de confirmado pelo link (spec 2026-11-21). */
    EMAIL_ALTERADO(false);

    private final boolean email;

    TipoNotificacao(boolean email) {
        this.email = email;
    }

    public boolean email() {
        return email;
    }
}
