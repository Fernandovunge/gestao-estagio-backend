package com.insutec.gestao_estagios.estudantes.dto;

import jakarta.validation.constraints.Pattern;
import com.insutec.gestao_estagios.shared.validacao.Regras;

import com.insutec.gestao_estagios.estudantes.entity.Disponibilidade;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Campos que o próprio estudante edita. Curso e ano são da coordenação. */
public record AtualizarPerfilRequest(
        @Size(max = 5000, message = "O resumo não pode exceder 5000 caracteres.")
        @Pattern(regexp = Regras.RESUMO, message = Regras.MSG_RESUMO)
        String resumo,

        @Size(max = 180, message = "A localização não pode exceder 180 caracteres.")
        @Pattern(regexp = Regras.LOCALIZACAO, message = Regras.MSG_LOCALIZACAO)
        String localizacao,

        Disponibilidade disponibilidade,

        @Size(max = 255, message = "O link do LinkedIn não pode exceder 255 caracteres.")
        String linkedinUrl,

        @Size(max = 255, message = "O link do GitHub não pode exceder 255 caracteres.")
        String githubUrl,

        @Size(max = 10, message = "Pode indicar no máximo 10 idiomas.")
        List<@Valid @NotNull IdiomaRequest> idiomas,

        /** Aceita deslocar-se para outra cidade ou para o local da vaga. Omitido = não. */
        Boolean aceitaDeslocar,

        /** Áreas de interesse profissional (até 3); null = não mexe. */
        @Size(max = 3, message = "Escolha no máximo 3 áreas.")
        List<@NotNull Long> areasInteresse
) {
}
