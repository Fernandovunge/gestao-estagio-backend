package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.estagios.entity.EstadoRegisto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record RegistoResponse(
        Long id,
        LocalDate data,
        String atividades,
        BigDecimal horas,
        EstadoRegisto estado,
        boolean noPrazo,
        boolean diaDeTrabalho,
        String comentarioDevolucao,
        Instant submetidoEm,
        Instant devolvidoEm,
        Instant validadoEm,
        Instant prazoCorrecao,
        List<Ref> tarefas) {
}
