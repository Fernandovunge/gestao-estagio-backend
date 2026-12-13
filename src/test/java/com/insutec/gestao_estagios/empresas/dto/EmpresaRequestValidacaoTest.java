package com.insutec.gestao_estagios.empresas.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** As mensagens de validação das empresas têm de dizer qual é o campo. */
class EmpresaRequestValidacaoTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private static Set<String> mensagens(Set<? extends ConstraintViolation<?>> violacoes) {
        return violacoes.stream().map(ConstraintViolation::getMessage).collect(Collectors.toSet());
    }

    @Test
    void registoComCamposEmFaltaIndicaCadaCampo() {
        var violacoes = validator.validate(new RegistrarEmpresaRequest(" ", " ", " ", null, null, null, null, " "));

        assertThat(mensagens(violacoes)).contains(
                "O nome da empresa é obrigatório.",
                "O NIF é obrigatório.",
                "O email de contacto é obrigatório.",
                "A senha é obrigatória.");
    }

    @Test
    void registoComEmailInvalidoETextosLongosIndicaOCampo() {
        String longo = "x".repeat(300);
        var violacoes = validator.validate(new RegistrarEmpresaRequest(
                longo, "5417000001", "nao-e-email", "9".repeat(31), longo, longo, "y".repeat(5001), "Kianda#Estagios26"));

        assertThat(mensagens(violacoes)).containsExactlyInAnyOrder(
                "O nome da empresa não pode exceder 150 caracteres.",
                "O email de contacto não é válido.",
                "O telefone deve ter 9 dígitos e começar por 9 ou 2 (pode ter +244).",
                "O endereço não pode exceder 255 caracteres.",
                "O setor de atividade não pode exceder 100 caracteres.",
                "A descrição não pode exceder 5000 caracteres.");
    }

    @Test
    void atualizacaoComCamposInvalidosIndicaCadaCampo() {
        var violacoes = validator.validate(new AtualizarEmpresaRequest(" ", "nao-e-email", null, null, null, null, null, null, null, null));

        assertThat(mensagens(violacoes)).containsExactlyInAnyOrder(
                "O nome da empresa é obrigatório.",
                "O email de contacto não é válido.");
    }
}
