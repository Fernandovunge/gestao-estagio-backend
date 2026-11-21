package com.insutec.gestao_estagios.shared.validacao;

import jakarta.validation.ConstraintValidatorContext;

/** A mensagem fixa de cada validador (as anotações não a repetem). */
final class Mensagem {

    private Mensagem() {
    }

    static void definir(boolean ok, ConstraintValidatorContext ctx, String mensagem) {
        if (!ok && ctx != null) {
            ctx.disableDefaultConstraintViolation();
            ctx.buildConstraintViolationWithTemplate(mensagem).addConstraintViolation();
        }
    }
}
