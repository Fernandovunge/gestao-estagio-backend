package com.insutec.gestao_estagios.shared.validacao;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.net.URI;
import java.util.Locale;

public class WebsiteValidador implements ConstraintValidator<WebsiteValido, String> {

    public static final String MENSAGEM = "O website deve começar por http:// ou https://.";
    static final int MAXIMO = 255;

    @Override
    public boolean isValid(String valor, ConstraintValidatorContext ctx) {
        boolean ok = valido(valor);
        Mensagem.definir(ok, ctx, MENSAGEM);
        return ok;
    }

    static boolean valido(String valor) {
        if (valor == null || valor.isBlank()) {
            return true;
        }
        String v = valor.trim();
        if (v.length() > MAXIMO || v.chars().anyMatch(Character::isWhitespace)) {
            return false;
        }
        try {
            URI u = new URI(v);
            String esquema = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
            return (esquema.equals("http") || esquema.equals("https")) && u.getHost() != null && u.getHost().contains(".");
        } catch (Exception e) {
            return false;
        }
    }
}
