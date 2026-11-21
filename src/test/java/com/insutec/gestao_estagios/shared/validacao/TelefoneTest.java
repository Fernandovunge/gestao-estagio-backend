package com.insutec.gestao_estagios.shared.validacao;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TelefoneTest {

    @Test
    void normalizaMoveisEFixosDeAngola() {
        assertThat(Telefone.normalizar("923456789")).isEqualTo("+244 923 456 789");
        assertThat(Telefone.normalizar("923 456 789")).isEqualTo("+244 923 456 789");
        assertThat(Telefone.normalizar("+244 222 123 456")).isEqualTo("+244 222 123 456");
        assertThat(Telefone.normalizar("+244923456789")).isEqualTo("+244 923 456 789");
    }

    @Test
    void vazioEhNulo() {
        assertThat(Telefone.normalizar("")).isNull();
        assertThat(Telefone.normalizar("   ")).isNull();
        assertThat(Telefone.normalizar(null)).isNull();
    }

    @Test
    void recusaOQueNaoEhUmTelefoneAngolano() {
        for (String v : new String[]{"823456789", "92345678", "9234567890", " 244923456789", "ext. 12", "92345678a"}) {
            assertThat(Telefone.valido(v)).as(v).isFalse();
            assertThatThrownBy(() -> Telefone.normalizar(v)).as(v).isInstanceOf(IllegalArgumentException.class)
                    .hasMessage(Telefone.MENSAGEM);
        }
    }

    @Test
    void validadorAceitaVazioERecusaInvalido() {
        TelefoneValidador v = new TelefoneValidador();
        assertThat(v.isValid(null, null)).isTrue();
        assertThat(v.isValid("", null)).isTrue();
        assertThat(v.isValid("923456789", null)).isTrue();
        assertThat(v.isValid("12345", null)).isFalse();
        assertThat(Telefone.MENSAGEM).isEqualTo("O telefone deve ter 9 dígitos e começar por 9 ou 2 (pode ter +244).");
    }
}
