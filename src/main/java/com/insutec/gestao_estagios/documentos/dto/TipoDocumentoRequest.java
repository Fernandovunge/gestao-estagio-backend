package com.insutec.gestao_estagios.documentos.dto;

import com.insutec.gestao_estagios.documentos.entity.AplicaA;
import com.insutec.gestao_estagios.documentos.entity.OrigemDocumento;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TipoDocumentoRequest(
        @NotBlank(message = "O nome do tipo de documento é obrigatório.")
        @Size(max = 120, message = "O nome não pode exceder 120 caracteres.")
        String nome,

        @Size(max = 500, message = "A descrição não pode exceder 500 caracteres.")
        String descricao,

        @NotNull(message = "Indique se o documento é obrigatório.")
        Boolean obrigatorio,

        // A empresa vê este tipo de documento dos seus candidatos.
        // Omitido: false ao criar; mantém o valor atual ao editar.
        Boolean visivelParaEmpresa,
        // Omitida: ESTUDANTE ao criar; mantém a atual ao editar.
        OrigemDocumento origem,
        // Só para origem ESTUDANTE. Omitido: true ao criar; mantém o valor atual ao editar.
        Boolean exigeValidacao,
        // A quem se aplica (se for obrigatório). Omitido: TODOS ao criar; mantém o valor atual ao editar.
        AplicaA aplicaA
) {

    /** Sem a quem se aplica (mantém o atual, ou TODOS ao criar). */
    public TipoDocumentoRequest(String nome, String descricao, Boolean obrigatorio, Boolean visivelParaEmpresa,
                                OrigemDocumento origem, Boolean exigeValidacao) {
        this(nome, descricao, obrigatorio, visivelParaEmpresa, origem, exigeValidacao, null);
    }
}
