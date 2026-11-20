package com.insutec.gestao_estagios.shared.seguranca;

import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** As 6 regras da senha forte (spec 2026-11-20), pela ordem; a mesma tabela está no frontend. */
class PoliticaSenhaTest {

    private static final String TAMANHO_8 = "A senha deve ter entre 8 e 72 caracteres.";
    private static final String TAMANHO_12 = "A senha deve ter entre 12 e 72 caracteres.";
    private static final String MAIUSCULAS = "A senha precisa de uma letra maiúscula e de uma minúscula.";
    private static final String ALGARISMO = "A senha precisa de um algarismo.";
    private static final String SIMBOLO = "A senha precisa de um símbolo (por exemplo # ! @ ?).";
    private static final String PADROES = "A senha não pode ter sequências nem repetições (por exemplo 1234, abcd, aaaa).";
    private static final String PESSOAL = "A senha não pode conter o seu nome nem o seu email.";

    private final PoliticaSenha politica = new PoliticaSenha();

    @ParameterizedTest(name = "{0} (mínimo {1}) → {2}")
    @CsvSource(delimiter = '|', nullValues = "-", value = {
            "Ab#1|8|TAMANHO_8",
            "abcdef#1x|8|MAIUSCULAS",
            "Abcdefgh#|8|ALGARISMO",
            "Abcdefgh1|8|SIMBOLO",
            "Xy#0000k9|8|PADROES",
            "Xy#1234k9|8|PADROES",
            "Qw#dcbaz9|8|PADROES",
            "Manuel#2027x|8|PESSOAL",
            "Xp#ANA.manuel9|8|PESSOAL",
            "Insutec#2026|8|-",
            "SenhaForte#2026|8|-",
            "MeuEstagio@Insutec26|8|-",
            "Conceição#2027|8|-",
            "Kz€Lu7mpx|8|-",
            "Curta#2027x|12|TAMANHO_12",
            "12345678|8|MAIUSCULAS",
    })
    void regrasPelaOrdem(String senha, int minimo, String esperado) {
        assertThat(politica.erro(senha, minimo, "Ana Manuel", "ana.manuel@insutec.ao").orElse(null)).isEqualTo(mensagem(esperado));
    }

    @Test
    void nomeComPartesCurtasNaoConta() {
        assertThat(politica.erro("Ana#Sa2027x", 8, "Ana Sá", "ana@x.ao")).isEmpty();
    }

    @Test
    void nomeComAcentosIgnoraAcentos() {
        assertThat(politica.erro("Xx#Joao2027", 8, "João Pedro", null)).contains(PESSOAL);
    }

    @Test
    void semNomeNemEmailNaoAplicaARegraPessoal() {
        assertThat(politica.erro("Manuel#2027x", 8, null, null)).isEmpty();
    }

    @Test
    void maisDe72Caracteres() {
        assertThat(politica.erro("Aa#9" + "x".repeat(69), 8, null, null)).contains(TAMANHO_8);
        assertThat(politica.erro("Aa#9" + "kqzm".repeat(17), 8, null, null)).isEmpty();
    }

    @Test
    void maisDe72BytesEmUtf8EhRecusadoComoTamanho() {
        // 26 caracteres mas 80 bytes: o BCrypt não aceita mais de 72 bytes.
        String emojis = "Senha#1x" + "\uD83D\uDE00".repeat(18);
        assertThat(politica.erro(emojis, 8, null, null)).contains(TAMANHO_8);
    }

    @Test
    void exigirLancaComAMesmaMensagem() {
        assertThatThrownBy(() -> politica.exigir("abcdef#1x", 8, null, null))
                .isInstanceOf(RegraNegocioException.class).hasMessage(MAIUSCULAS);
    }

    private static String mensagem(String chave) {
        if (chave == null) return null;
        return switch (chave) {
            case "TAMANHO_8" -> TAMANHO_8;
            case "TAMANHO_12" -> TAMANHO_12;
            case "MAIUSCULAS" -> MAIUSCULAS;
            case "ALGARISMO" -> ALGARISMO;
            case "SIMBOLO" -> SIMBOLO;
            case "PADROES" -> PADROES;
            case "PESSOAL" -> PESSOAL;
            default -> throw new IllegalArgumentException(chave);
        };
    }
}
