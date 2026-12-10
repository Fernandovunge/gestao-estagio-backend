package com.insutec.gestao_estagios.vagas.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import jakarta.validation.Valid;

import java.time.LocalDate;
import java.util.List;

/**
 * Editar uma vaga (os campos do criar). confirmarCriticas: a empresa já viu o aviso das alterações críticas.
 * competencias e cursoIds (opcionais) gravam-se na mesma transação: um só 409 e um só aviso aos candidatos.
 */
public record EditarVagaRequest(
        @NotBlank(message = "O título é obrigatório.")
        @Size(max = 180)
        String titulo,
        @NotBlank(message = "A descrição é obrigatória.")
        String descricao,
        String requisitos,
        @NotBlank(message = "A área de formação é obrigatória.")
        @Size(max = 120)
        String areaFormacao,
        @NotBlank(message = "A modalidade é obrigatória.")
        String modalidade,
        @Size(max = 180)
        String localizacao,
        @NotNull(message = "O número de vagas é obrigatório.")
        @Min(value = 1, message = "Deve existir pelo menos uma vaga.")
        @Max(value = 10000, message = "O número de vagas é demasiado elevado.")
        Integer numeroVagas,
        @NotNull(message = "A data-limite é obrigatória.")
        LocalDate dataLimiteCandidatura,
        Boolean confirmarCriticas,
        /** Opcional: substitui as competências pedidas na mesma gravação (null = não mexe). */
        @Size(max = 30, message = "Pode indicar no máximo 30 competências.")
        List<@Valid @NotNull VagaCompetenciaRequest> competencias,
        /** Opcional: substitui os cursos-alvo na mesma gravação (null = não mexe). */
        @Size(max = 30, message = "Pode indicar no máximo 30 cursos.")
        List<@NotNull Long> cursoIds,

        /** Requisitos obrigatórios (fase de elegibilidade): só os cursos-alvo; omitido = não. */
        Boolean soCursosIndicados,
        /** Ano curricular mínimo (1–5); null = qualquer ano. */
        @Min(value = 1, message = "O ano mínimo deve estar entre 1 e 5.")
        @Max(value = 5, message = "O ano mínimo deve estar entre 1 e 5.")
        Short anoMinimo,
        /** A modalidade é obrigatória (quem só quer remoto sem se deslocar fica de fora); omitido = não. */
        Boolean modalidadeExigida
) {
}
