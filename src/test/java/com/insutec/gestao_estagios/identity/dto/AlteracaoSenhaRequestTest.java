package com.insutec.gestao_estagios.identity.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AlteracaoSenhaRequestTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void senhaAtualCurtaEhAceitePorqueEhVerificadaContraAGuardada() {
        // Contas antigas podem ter senhas com menos de 8 caracteres.
        assertThat(validator.validate(new AlteracaoSenhaRequest("1234", "NovaSenha#2026"))).isEmpty();
    }

    @Test
    void senhaAtualDemasiadoLongaTemMensagemCorreta() {
        assertThat(validator.validate(new AlteracaoSenhaRequest("x".repeat(73), "NovaSenha#2026")))
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("A senha atual não pode exceder 72 caracteres.");
    }

    @Test
    void senhaAtualEmFaltaTemMensagemCorreta() {
        assertThat(validator.validate(new AlteracaoSenhaRequest(" ", "NovaSenha#2026")))
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("A senha atual é obrigatória.");
    }
}
