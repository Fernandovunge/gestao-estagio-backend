package com.insutec.gestao_estagios.cursos.dto;

import com.insutec.gestao_estagios.cursos.entity.PlanoCurso;

import java.math.BigDecimal;
import java.util.List;

public record PlanoCursoResponse(Long cursoId, BigDecimal totalHoras, List<Modulo> modulos) {

    public record Modulo(Long id, String nome, String objetivo, BigDecimal horas, List<Atividade> atividades) {
    }

    public record Atividade(Long id, String titulo, String descricao) {
    }

    public static PlanoCursoResponse de(PlanoCurso p) {
        List<Modulo> modulos = p.getModulos().stream().map(m -> new Modulo(m.getId(), m.getNome(), m.getObjetivo(), m.getHoras(),
                m.getAtividades().stream().map(a -> new Atividade(a.getId(), a.getTitulo(), a.getDescricao())).toList())).toList();
        BigDecimal total = modulos.stream().map(Modulo::horas).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new PlanoCursoResponse(p.getCurso().getId(), total, modulos);
    }
}
