package com.insutec.gestao_estagios.shared.seguranca;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/**
 * Senhas temporárias para contas criadas por outra pessoa.
 * Sem caracteres fáceis de confundir (0/O/o, 1/l/I), porque a senha
 * pode ser ditada ou copiada à mão.
 */
@Component
public class GeradorSenhaTemporaria {

    private static final String ALFABETO =
            "ABCDEFGHJKMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789";
    private static final int TAMANHO = 12;
    private static final SecureRandom RANDOM = new SecureRandom();

    public String gerar() {
        StringBuilder senha = new StringBuilder(TAMANHO);
        for (int i = 0; i < TAMANHO; i++) {
            senha.append(ALFABETO.charAt(RANDOM.nextInt(ALFABETO.length())));
        }
        return senha.toString();
    }
}
