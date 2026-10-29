package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

public record EstagioResponse(
        Long id,
        EstadoEstagio estado,
        Ref estudante,
        String numeroEstudante,
        Ref vaga,
        Ref empresa,
        Ref supervisor,
        Ref orientador,
        LocalDate dataInicio,
        LocalDate dataFim,
        LocalDate inicioEfetivo,
        Integer horasSemanais,
        List<DayOfWeek> diasTrabalho,
        boolean atrasado,
        List<String> pendencias,
        boolean pedidoInterrupcaoAberto,
        String motivoInterrupcao) {
}
