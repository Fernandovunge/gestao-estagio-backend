package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Local do estágio; raio em metros (por omissão 300). */
public record LocalRequest(
        @NotNull(message = "A latitude é obrigatória.")
        @DecimalMin(value = "-90", message = "A latitude deve estar entre -90 e 90.")
        @DecimalMax(value = "90", message = "A latitude deve estar entre -90 e 90.") Double latitude,
        @NotNull(message = "A longitude é obrigatória.")
        @DecimalMin(value = "-180", message = "A longitude deve estar entre -180 e 180.")
        @DecimalMax(value = "180", message = "A longitude deve estar entre -180 e 180.") Double longitude,
        @Min(value = 100, message = "O raio deve estar entre 100 e 2000 metros.")
        @Max(value = 2000, message = "O raio deve estar entre 100 e 2000 metros.") Integer raioMetros) {
}
