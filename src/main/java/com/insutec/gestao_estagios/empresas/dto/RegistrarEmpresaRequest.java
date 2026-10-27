package com.insutec.gestao_estagios.empresas.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegistrarEmpresaRequest(

        @NotBlank
        @Size(max = 150)
        String nome,

        @NotBlank
        @Size(max = 30)
        String nif,

        @NotBlank
        @Email
        @Size(max = 254)
        String emailContacto,

        @Size(max = 30)
        String telefone,

        @Size(max = 255)
        String endereco,

        @Size(max = 100)
        String setorAtividade,

        @Size(max = 5000)
        String descricao
) {
}
