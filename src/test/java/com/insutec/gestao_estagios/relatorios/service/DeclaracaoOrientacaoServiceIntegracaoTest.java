package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.relatorios.controller.RelatoriosController;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "spring.datasource.hikari.connection-init-sql=SET TIME ZONE 'UTC'"})
class DeclaracaoOrientacaoServiceIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_relatorios_declaracao";
    private static final String NO_ANO = "2026-10-20T10:00:00Z";
    private static DadosCoordenacao dados;

    @TestConfiguration
    static class Configuracao {
        @Bean
        @Primary
        Clock relogioFixo() {
            return Clock.fixed(Instant.parse("2026-12-04T09:30:00Z"), ZoneOffset.UTC);
        }
    }

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private RelatoriosController controlador;
    @Autowired private DeclaracaoOrientacaoService declaracao;
    @Autowired private JdbcTemplate jdbc;

    private long inst, ano, curso, empresa, orientador, coordenador;
    private Authentication coordenacao;

    @BeforeEach
    void preparar() {
        if (dados == null) dados = new DadosCoordenacao(jdbc);
        jdbc.update("delete from registo_acesso");
        inst = dados.instituicao();
        ano = jdbc.queryForObject("""
                insert into ano_letivo (instituicao_id, designacao, inicio, fim, ativo) values (?, '2026/2027', '2026-10-01', '2027-07-31', true)
                returning id""", Long.class, inst);
        curso = dados.curso(inst, "Engenharia Informática");
        empresa = dados.empresa("Kianda Tech");
        orientador = dados.orientador(inst, "Luís Almeida");
        coordenador = dados.usuario("INSTITUICAO", inst, "Marta Coordenadora");
        coordenacao = autenticacao(coordenador, "INSTITUICAO");
        SecurityContextHolder.getContext().setAuthentication(coordenacao);
    }

    private long avaliado(String nome, String estado, String avaliacao, String nota, String confirmado) {
        long e = dados.estudante(inst, curso, nome);
        long s = dados.estagio(e, empresa, orientador, estado, "2026-11-02", "2027-01-29", confirmado);
        if (avaliacao != null) dados.avaliacao(s, avaliacao, nota, "APROVADO", "300");
        return s;
    }

    @Test
    void soConcluidosFechados() {
        avaliado("Ana Costa", "CONCLUIDO", "FECHADA", "15.5", NO_ANO);
        avaliado("Bruno Lopes", "CONCLUIDO", "EM_CURSO", null, NO_ANO);
        avaliado("Carla Dias", "EM_CURSO", null, null, NO_ANO);
        avaliado("Duarte Silva", "CONCLUIDO", "FECHADA", "12.0", "2026-09-01T10:00:00Z");

        String html = declaracao.html(orientador, ano(null));
        assertThat(html).contains("Ana Costa").contains("15,5").contains("Engenharia Informática").contains("Kianda Tech")
                .contains("2 nov. 2026")
                .doesNotContain("Bruno Lopes").doesNotContain("Carla Dias").doesNotContain("Duarte Silva");
    }

    private Ambito ano(Long id) {
        return DadosCoordenacao.ambito(inst, id == null ? ano : id, "2026-10-01", "2027-07-31", null, null, null);
    }

    @Test
    void texto() throws Exception {
        avaliado("Ana Costa", "CONCLUIDO", "FECHADA", "15.5", NO_ANO);
        String html = declaracao.html(orientador, ano(null));
        assertThat(html).contains("Declaração de Orientação").contains("RC-C-2026-12")
                .contains("Declara-se, para os devidos efeitos, que Luís Almeida orientou, no ano letivo 2026/2027, os seguintes estágios curriculares:")
                .contains("<th>Estudante</th><th>Curso</th><th>Entidade</th><th>Período</th><th class=\"n\">Classificação</th>")
                .contains("Luanda, 4 de dezembro de 2026.").contains("A Coordenação de Estágios")
                .contains("<td class=\"rotulo\">Orientador</td><td>Luís Almeida</td>");

        ResponseEntity<byte[]> r = controlador.declaracaoOrientacao(orientador, ano, coordenacao);
        try (var pdf = Loader.loadPDF(r.getBody())) {
            assertThat(new PDFTextStripper().getText(pdf)).contains("Luanda, 4 de dezembro de 2026.").contains("A Coordenação de Estágios");
        }
    }

    @Test
    void semEstagios() {
        avaliado("Bruno Lopes", "CONCLUIDO", "EM_CURSO", null, NO_ANO);
        assertThatThrownBy(() -> controlador.declaracaoOrientacao(orientador, ano, coordenacao))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Este orientador não tem estágios concluídos e avaliados no ano letivo.");
    }

    @Test
    void orientadorAlheio() {
        long outra = dados.instituicao();
        long alheio = dados.orientador(outra, "Alheio");
        long estudante = dados.estudante(inst, curso, "Não é orientador");
        assertThatThrownBy(() -> controlador.declaracaoOrientacao(alheio, ano, coordenacao))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Orientador não encontrado.");
        assertThatThrownBy(() -> controlador.declaracaoOrientacao(estudante, ano, coordenacao))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Orientador não encontrado.");
    }

    @Test
    void nomeDoFicheiro() {
        avaliado("Ana Costa", "CONCLUIDO", "FECHADA", "15.5", NO_ANO);
        ResponseEntity<byte[]> r = controlador.declaracaoOrientacao(orientador, null, coordenacao);
        assertThat(new String(r.getBody(), 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
        assertThat(r.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
                .startsWith("attachment").contains("Declaracao_de_Orientacao_Luis_Almeida_2026-2027.pdf");
    }

    @Test
    void registaEmissao() {
        avaliado("Ana Costa", "CONCLUIDO", "FECHADA", "15.5", NO_ANO);
        controlador.declaracaoOrientacao(orientador, ano, coordenacao);
        assertThat(jdbc.queryForList("select identificador from registo_acesso where evento = 'RELATORIO_EMITIDO'", String.class))
                .containsExactly("coordenacao:declaracao:" + orientador + ":" + ano + ":pdf");
    }

    @Test
    void soCoordenacao() {
        for (String papel : new String[]{"EMPRESA", "ADMIN", "ORIENTADOR"}) {
            Authentication a = autenticacao(coordenador, papel);
            SecurityContextHolder.getContext().setAuthentication(a);
            assertThatThrownBy(() -> controlador.declaracaoOrientacao(orientador, ano, a)).isInstanceOf(AuthorizationDeniedException.class);
        }
    }
}
