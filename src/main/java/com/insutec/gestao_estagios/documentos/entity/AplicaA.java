package com.insutec.gestao_estagios.documentos.entity;

import com.insutec.gestao_estagios.documentos.service.FaseEstudante.Fase;

/** A quem se aplica um documento obrigatório, pela fase do estágio do estudante. Num opcional não tem efeito. */
public enum AplicaA {
    /** Todos os estudantes. */
    TODOS,
    /** Quem ainda não começou o estágio: sem estágio ou em preparação (trava o início). */
    ATE_INICIO,
    /** Só quem ainda não tem estágio (conta para se candidatar; não trava quem já tem estágio). */
    SEM_ESTAGIO;

    public boolean aplica(Fase fase) {
        return switch (this) {
            case TODOS -> true;
            case ATE_INICIO -> fase == Fase.SEM_ESTAGIO || fase == Fase.PREPARACAO;
            case SEM_ESTAGIO -> fase == Fase.SEM_ESTAGIO;
        };
    }

    /** Quantos abrange: SEM_ESTAGIO < ATE_INICIO < TODOS (alargar = aumentar). */
    public int alcance() {
        return switch (this) {
            case SEM_ESTAGIO -> 0;
            case ATE_INICIO -> 1;
            case TODOS -> 2;
        };
    }

    /**
     * A mesma regra em SQL: verdadeiro quando o tipo (coluna {@code colunaAplicaA}) se aplica à fase dada pela
     * expressão {@code expressaoFase} (ex.: {@link com.insutec.gestao_estagios.documentos.service.FaseEstudante#SQL_FASE}).
     */
    public static String sqlAplica(String colunaAplicaA, String expressaoFase) {
        return "(" + colunaAplicaA + " = 'TODOS' or (" + colunaAplicaA + " = 'ATE_INICIO' and " + expressaoFase
                + " in ('SEM_ESTAGIO', 'PREPARACAO')) or (" + colunaAplicaA + " = 'SEM_ESTAGIO' and " + expressaoFase
                + " = 'SEM_ESTAGIO'))";
    }
}
