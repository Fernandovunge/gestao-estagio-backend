package com.insutec.gestao_estagios.falhas;

/** O que falhou em segundo plano (spec 2026-11-16-alertas-falhas-admin). */
public enum TipoFalha {
    /** Um vetor esgotou as tentativas e ficou em ERRO. */
    IA_VETOR,
    /** Uma volta inteira do cálculo de vetores falhou (base, resposta inesperada). */
    IA_LOTE,
    /** O serviço de IA está em baixo há mais de 30 minutos. */
    IA_INDISPONIVEL,
    /** O início ou fim automático de um estágio falhou. */
    ESTAGIO_TRANSICAO,
    /** O fecho de um prazo (ou de todos os prazos) das atividades falhou. */
    ATIVIDADE_PRAZO,
    /** Um email esgotou as tentativas. */
    EMAIL,
    /** O relatório semanal de uma empresa não foi posto na fila (relatórios, passo 2). */
    RELATORIO_SEMANAL
}
