package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.estagios.entity.Aviso;
import com.insutec.gestao_estagios.estagios.entity.EstadoRegisto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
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
        List<Ref> tarefas,
        // ---- Presença (Fase 5) ----
        Instant entradaEm,
        Instant saidaEm,
        LocalTime horaEntradaPrevista,
        LocalTime horaSaidaPrevista,
        List<Aviso> avisos,
        String motivoFalta,
        /** null para quem não pode ver as coordenadas. */
        PresencaLocal entrada,
        PresencaLocal saida) {
}
