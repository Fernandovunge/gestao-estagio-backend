package com.insutec.gestao_estagios.shared.seguranca;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/**
 * Senhas temporárias para contas criadas por outra pessoa. Cumprem sempre a regra da senha forte (maiúscula,
 * minúscula, algarismo e símbolo, sem sequências), sem caracteres fáceis de confundir (0/O/o, 1/l/I) e com
 * símbolos fáceis de ditar, porque a senha pode ser ditada ou copiada à mão.
 */
@Component
public class GeradorSenhaTemporaria {

    private static final String MAIUSCULAS = "ABCDEFGHJKMNPQRSTUVWXYZ";
    private static final String MINUSCULAS = "abcdefghjkmnpqrstuvwxyz";
    private static final String ALGARISMOS = "23456789";
    private static final String SIMBOLOS = "#@!?%+=";
    private static final String ALFABETO = MAIUSCULAS + MINUSCULAS + ALGARISMOS + SIMBOLOS;
    private static final int TAMANHO = 12;
    private static final SecureRandom RANDOM = new SecureRandom();
    private final PoliticaSenha politica = new PoliticaSenha();

    public String gerar() {
        String senha;
        do {
            senha = tentar();
        } while (politica.erro(senha, PoliticaSenha.MINIMO_GESTAO, null, null).isPresent());
        return senha;
    }

    /** Um de cada tipo em posições aleatórias, o resto do alfabeto todo. */
    private static String tentar() {
        char[] c = new char[TAMANHO];
        for (int i = 0; i < TAMANHO; i++) {
            c[i] = um(ALFABETO);
        }
        String[] obrigatorios = {MAIUSCULAS, MINUSCULAS, ALGARISMOS, SIMBOLOS};
        java.util.List<Integer> posicoes = new java.util.ArrayList<>();
        for (int i = 0; i < TAMANHO; i++) posicoes.add(i);
        java.util.Collections.shuffle(posicoes, RANDOM);
        for (int k = 0; k < obrigatorios.length; k++) {
            c[posicoes.get(k)] = um(obrigatorios[k]);
        }
        return new String(c);
    }

    private static char um(String conjunto) {
        return conjunto.charAt(RANDOM.nextInt(conjunto.length()));
    }
}
