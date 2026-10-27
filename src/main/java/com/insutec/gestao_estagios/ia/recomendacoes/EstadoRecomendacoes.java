package com.insutec.gestao_estagios.ia.recomendacoes;

public enum EstadoRecomendacoes {
    /** Recomendações calculadas. */
    PRONTO,
    /** O perfil do estudante ainda não foi processado pela IA. */
    A_CALCULAR,
    /** O estudante já confirmou um estágio: não pode candidatar-se a outras vagas. */
    JA_CONFIRMOU
}
