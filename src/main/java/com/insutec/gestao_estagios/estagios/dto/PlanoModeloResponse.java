package com.insutec.gestao_estagios.estagios.dto;

import java.time.Instant;
import java.util.List;

/**
 * Plano Base (spec 2026-11-16). completo: pode ser mostrado numa vaga; avisos: o que falta ou não bate certo
 * (não impedem gravar); vagas: as vagas publicadas que o mostram.
 */
public record PlanoModeloResponse(
        Long id,
        String nome,
        String descricao,
        boolean ativo,
        String departamento,
        String regime,
        String objetivoGeral,
        List<String> objetivosEspecificos,
        List<Curso> cursos,
        List<String> competencias,
        List<Fase> fases,
        List<Item> atividades,
        boolean completo,
        List<String> avisos,
        List<VagaRef> vagas,
        Instant atualizadoEm) {

    public record Curso(Long id, String nome) {
    }

    public record Fase(Long id, int ordem, String nome, String finalidade) {
    }

    public record Item(Long id, int ordem, String titulo, String descricao, int diaPrazo, Long faseId, String codigo,
                       String objetivo, List<String> competencias, String orientacoes, Integer diaInicio,
                       String responsavel, String resultadoEsperado, String criterioConclusao, String evidencia) {
    }

    public record VagaRef(Long id, String titulo) {
    }
}
