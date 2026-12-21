package com.insutec.gestao_estagios.anoletivo.entity;

/**
 * As etapas comuns do ano letivo, pela ordem em que começam. A preparação, os estágios e a avaliação não são etapas:
 * cada empresa marca as datas do seu estágio (o painel mostra-os no percurso dos estudantes).
 */
public enum TipoEtapa {
    REGISTO_DOCUMENTACAO("Registo e documentação"),
    CANDIDATURAS("Candidaturas");

    private final String nome;

    TipoEtapa(String nome) {
        this.nome = nome;
    }

    public String nome() {
        return nome;
    }
}
