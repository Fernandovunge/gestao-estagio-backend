package com.insutec.gestao_estagios.shared.validacao;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WebsiteValidadorTest {

    private final WebsiteValidador v = new WebsiteValidador();

    @Test
    void soHttpOuHttps() {
        assertThat(v.isValid("https://dell.com", null)).isTrue();
        assertThat(v.isValid("http://www.kianda.ao/sobre", null)).isTrue();
        assertThat(v.isValid(null, null)).isTrue();
        assertThat(v.isValid("", null)).isTrue();
        assertThat(v.isValid("dell.com", null)).isFalse();
        assertThat(v.isValid("ftp://x.ao", null)).isFalse();
        assertThat(v.isValid("javascript:alert(1)", null)).isFalse();
        assertThat(v.isValid("https://", null)).isFalse();
        assertThat(v.isValid("https://" + "a".repeat(245) + ".ao", null)).isFalse();
        assertThat(WebsiteValidador.MENSAGEM).isEqualTo("O website deve começar por http:// ou https://.");
    }
}
