package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/** "Saí": atividades do dia e localização no momento (opcional). */
public record SaidaRequest(
        @NotBlank(message = "Descreva as atividades do dia.")
        @Size(min = 10, max = 2000, message = "As atividades devem ter entre 10 e 2000 caracteres.") String atividades,
        List<Long> tarefaIds,
        Double latitude,
        Double longitude,
        Double precisaoMetros) {
}
