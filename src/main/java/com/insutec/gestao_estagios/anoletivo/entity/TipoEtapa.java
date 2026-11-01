package com.insutec.gestao_estagios.anoletivo.entity;

/** As cinco etapas do ano letivo, pela ordem em que começam. */
public enum TipoEtapa {
    REGISTO_DOCUMENTACAO("Registo e documentação"),
    CANDIDATURAS("Candidaturas"),
    PREPARACAO("Preparação dos estágios"),
    ESTAGIOS("Estágios"),
    RELATORIOS_AVALIACAO("Relatórios e avaliação");

    private final String nome;

    TipoEtapa(String nome) {
        this.nome = nome;
    }

    public String nome() {
        return nome;
    }
}
