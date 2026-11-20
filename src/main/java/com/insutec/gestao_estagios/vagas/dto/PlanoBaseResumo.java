package com.insutec.gestao_estagios.vagas.dto;

import java.util.List;

/**
 * Resumo do Plano Base de uma vaga, só para a empresa (spec 2026-11-16 §3; o candidato deixou de o ver a 2026-11-20): objetivos, competências e as fases com
 * as atividades principais. Sem prazos, orientações nem responsáveis. Atividades sem fase ficam em "Geral".
 */
public record PlanoBaseResumo(Long modeloId, String objetivoGeral, List<String> objetivosEspecificos,
                              List<String> competencias, List<Fase> fases) {

    public record Fase(String nome, String finalidade, List<Atividade> atividades) {
    }

    public record Atividade(String titulo, String resultadoEsperado) {
    }
}
