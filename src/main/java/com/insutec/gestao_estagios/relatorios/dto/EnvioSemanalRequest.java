package com.insutec.gestao_estagios.relatorios.dto;

import jakarta.validation.constraints.NotNull;

/** Liga ou desliga o envio semanal do relatório por email. */
public record EnvioSemanalRequest(@NotNull(message = "Indique se quer receber o relatório semanal.") Boolean ligado) {
}
