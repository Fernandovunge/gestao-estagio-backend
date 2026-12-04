package com.insutec.gestao_estagios.relatorios.modelo;

import java.util.Arrays;
import java.util.Optional;

/** Os relatórios da coordenação (spec 2026-12-04, secção 4.2): caminho na rota, código da referência e título. */
public enum TipoRelatorioCoordenacao {
    GERAL("geral", "G", "Relatório Geral de Acompanhamento"),
    ESTUDANTES("estudantes", "E", "Relatório de Estudantes"),
    ORIENTADORES("orientadores", "O", "Relatório de Professores-Orientadores"),
    PAUTA("pauta", "P", "Pauta Consolidada por Curso"),
    MAPA("mapa", "M", "Mapa Geral de Estágios"),
    SEM_ESTAGIO("sem-estagio", "A", "Estudantes sem Estágio"),
    TAXA("taxa", "T", "Taxa de Aprovação e Aproveitamento"),
    HORAS("horas", "H", "Assiduidade e Cumprimento de Horas"),
    ENTIDADES("entidades", "N", "Entidades Acolhedoras"),
    DOCUMENTACAO("documentacao", "D", "Controlo de Documentação");

    private final String caminho;
    private final String codigo;
    private final String titulo;

    TipoRelatorioCoordenacao(String caminho, String codigo, String titulo) {
        this.caminho = caminho;
        this.codigo = codigo;
        this.titulo = titulo;
    }

    public String caminho() {
        return caminho;
    }

    public String codigo() {
        return codigo;
    }

    public String titulo() {
        return titulo;
    }

    public static Optional<TipoRelatorioCoordenacao> deCaminho(String caminho) {
        return Arrays.stream(values()).filter(t -> t.caminho.equals(caminho)).findFirst();
    }
}
