package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.estagios.entity.Aviso;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Um registo submetido na fila "Por validar" do supervisor ou do orientador. */
public record PorValidarResponse(
        Long registoId,
        Long estagioId,
        Ref estudante,
        String numeroEstudante,
        LocalDate data,
        Instant entradaEm,
        Instant saidaEm,
        Integer pausaMinutos,
        BigDecimal horas,
        List<Aviso> avisos,
        String atividades,
        List<String> tarefas,
        Instant submetidoEm) {
}
