package com.insutec.gestao_estagios.notificacao.service;

import com.insutec.gestao_estagios.notificacao.entity.Notificacao;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static org.assertj.core.api.Assertions.assertThat;

class ModeloEmailTest {

    private final ModeloEmail modelo = new ModeloEmail("http://localhost:4200/");

    private static Notificacao aviso(String titulo, String link) {
        Notificacao n = new Notificacao();
        n.setDestinatario(usuario(10, "aluno@x.ao", "ESTUDANTE"));
        n.setTipo(TipoNotificacao.OFERTA_RECEBIDA);
        n.setTitulo(titulo);
        n.setMensagem("A Empresa 3 aprovou-o para «Vaga 5».");
        n.setLink(link);
        return n;
    }

    @Test
    void botaoApontaParaFrontend() {
        Email e = modelo.aviso(aviso("Recebeu uma oferta", "/estudante/candidaturas"));

        assertThat(e.para()).isEqualTo("aluno@x.ao");
        assertThat(e.assunto()).isEqualTo("Recebeu uma oferta");
        assertThat(e.html()).contains("href=\"http://localhost:4200/estudante/candidaturas\"");
        assertThat(e.texto()).contains("A Empresa 3 aprovou-o para «Vaga 5».")
                .contains("http://localhost:4200/estudante/candidaturas");
    }

    @Test
    void botaoNoAzulDoInsutec() {
        assertThat(modelo.aviso(aviso("Título", null)).html()).contains("background:#104cba").doesNotContain("#2a5eac");
    }

    @Test
    void semLinkApontaParaOInicio() {
        assertThat(modelo.aviso(aviso("Título", null)).html()).contains("href=\"http://localhost:4200/inicio\"");
    }

    @Test
    void escapaHtml() {
        Email e = modelo.aviso(aviso("<script>x</script>", "/inicio"));

        assertThat(e.html()).contains("&lt;script&gt;").doesNotContain("<script>");
    }

    @Test
    void senhaApareceNoTextoENoHtml() {
        Email e = modelo.senhaTemporaria("coord@insutec.ao", "Ana", "Tmp#1234abc");

        assertThat(e.para()).isEqualTo("coord@insutec.ao");
        assertThat(e.texto()).contains("Tmp#1234abc").contains("coord@insutec.ao");
        assertThat(e.html()).contains("Tmp#1234abc").contains("http://localhost:4200/login");
    }

    @Test
    void conviteLevaOLinkEAValidade() {
        Email e = modelo.conviteEmpresa("rh@empresa.ao", "Empresa X", "http://localhost:4200/ativar-conta?token=abc",
                Instant.parse("2026-11-06T09:00:00Z"));

        assertThat(e.texto()).contains("http://localhost:4200/ativar-conta?token=abc").contains("06/11/2026 10:00");
        assertThat(e.html()).contains("Empresa X");
    }

    @Test
    void senhaRepostaNaoDizQueAContaENova() {
        Email e = modelo.senhaReposta("sup@x.ao", "Carlos", "Nova#123abc");

        assertThat(e.assunto()).isEqualTo("Nova senha temporária");
        assertThat(e.texto()).contains("Nova#123abc").contains("foi reposta").doesNotContain("está pronta");
        assertThat(e.html()).contains("Nova#123abc").contains("http://localhost:4200/login");
    }

    @Test
    void linkRedefinicaoLevaOLinkEAValidade() {
        Email e = modelo.linkRedefinicao("admin2@insutec.ao", "Ana", "http://localhost:4200/redefinir-senha?token=xyz",
                Instant.parse("2026-11-05T09:00:00Z"));

        assertThat(e.para()).isEqualTo("admin2@insutec.ao");
        assertThat(e.assunto()).isEqualTo("Definir uma nova senha");
        assertThat(e.texto()).contains("http://localhost:4200/redefinir-senha?token=xyz").contains("05/11/2026 10:00");
        assertThat(e.html()).contains("href=\"http://localhost:4200/redefinir-senha?token=xyz\"");
    }
}
