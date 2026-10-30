package com.insutec.gestao_estagios.anoletivo.dto;

import com.insutec.gestao_estagios.anoletivo.entity.TipoEtapa;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record EtapaRequest(
        @NotNull(message = "Indique a etapa.") TipoEtapa tipo,
        @NotNull(message = "Indique a data de início da etapa.") LocalDate inicio,
        @NotNull(message = "Indique a data de fim da etapa.") LocalDate fim
) {
}
