package com.insutec.gestao_estagios.shared.validacao;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class TelefoneValidador implements ConstraintValidator<TelefoneValido, String> {

    @Override
    public boolean isValid(String valor, ConstraintValidatorContext ctx) {
        boolean ok = Telefone.valido(valor);
        Mensagem.definir(ok, ctx, Telefone.MENSAGEM);
        return ok;
    }
}
