package com.insutec.gestao_estagios.vagas.dto;

import java.util.List;

/**
 * O que o candidato vê do Plano Base de uma vaga (spec 2026-11-16 §3): objetivos, competências e as fases com
 * as atividades principais. Sem prazos, orientações nem responsáveis. Atividades sem fase ficam em "Geral".
 */
public record PlanoBaseResumo(Long modeloId, String objetivoGeral, List<String> objetivosEspecificos,
                              List<String> competencias, List<Fase> fases) {

    public record Fase(String nome, String finalidade, List<Atividade> atividades) {
    }

    public record Atividade(String titulo, String resultadoEsperado) {
    }

    /** O mesmo conteúdo visível, sem olhar ao modelo de origem. */
    public boolean mesmoConteudo(PlanoBaseResumo outro) {
        return outro != null
                && java.util.Objects.equals(objetivoGeral, outro.objetivoGeral)
                && java.util.Objects.equals(objetivosEspecificos, outro.objetivosEspecificos)
                && java.util.Objects.equals(competencias, outro.competencias)
                && java.util.Objects.equals(fases, outro.fases);
    }
}
