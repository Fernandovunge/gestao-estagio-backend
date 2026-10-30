package com.insutec.gestao_estagios.documentos.dto;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/** Nomes dos ficheiros que a coordenação quer carregar (só para conferir a correspondência). */
public record SimularCarregamentoRequest(
        @NotEmpty(message = "Indique pelo menos um ficheiro.")
        List<String> nomes
) {
}
