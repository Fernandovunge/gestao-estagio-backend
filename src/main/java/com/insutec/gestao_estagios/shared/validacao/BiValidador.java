package com.insutec.gestao_estagios.shared.validacao;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class BiValidador implements ConstraintValidator<BiValido, String> {

    @Override
    public boolean isValid(String valor, ConstraintValidatorContext ctx) {
        String bi = Bi.normalizar(valor);
        boolean ok = bi == null || Bi.FORMATO.matcher(bi).matches();
        Mensagem.definir(ok, ctx, Bi.MENSAGEM);
        return ok;
    }
}
