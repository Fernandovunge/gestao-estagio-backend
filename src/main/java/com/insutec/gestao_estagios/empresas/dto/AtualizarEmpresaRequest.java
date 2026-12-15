package com.insutec.gestao_estagios.empresas.dto;

import jakarta.validation.constraints.Pattern;
import com.insutec.gestao_estagios.shared.validacao.Regras;
import com.insutec.gestao_estagios.shared.validacao.TelefoneValido;
import com.insutec.gestao_estagios.shared.validacao.WebsiteValido;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AtualizarEmpresaRequest(

        @NotBlank(message = "O nome da empresa é obrigatório.")
        @Size(max = 150, message = "O nome da empresa não pode exceder 150 caracteres.")
        String nome,

        @NotBlank(message = "O email de contacto é obrigatório.")
        @Email(message = "O email de contacto não é válido.")
        @Size(max = 254, message = "O email de contacto não pode exceder 254 caracteres.")
        @Pattern(regexp = Regras.EMAIL_INICIO, message = Regras.MSG_EMAIL_INICIO)
        String emailContacto,

        @TelefoneValido
        String telefone,

        @Size(max = 255, message = "O endereço não pode exceder 255 caracteres.")
        String endereco,

        @Size(max = 120, message = "A localidade não pode exceder 120 caracteres.")
        String localidade,

        @Size(max = 100, message = "O setor de atividade não pode exceder 100 caracteres.")
        @Pattern(regexp = Regras.TEXTO_LETRAS, message = Regras.MSG_SETOR)
        String setorAtividade,

        @Size(max = 5000, message = "A descrição não pode exceder 5000 caracteres.")
        String descricao,

        @Size(max = 150, message = "O nome do representante não pode exceder 150 caracteres.")
        @Pattern(regexp = Regras.NOME_PESSOA_OPCIONAL, message = Regras.MSG_NOME_PESSOA)
        String representanteNome,

        @Size(max = 100, message = "O cargo do representante não pode exceder 100 caracteres.")
        @Pattern(regexp = Regras.TEXTO_LETRAS, message = Regras.MSG_CARGO)
        String representanteCargo,

        @WebsiteValido
        String website
) {
}
