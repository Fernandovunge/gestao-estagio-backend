package com.insutec.gestao_estagios.relatorios.controller;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.relatorios.controller.RelatoriosController;
import com.insutec.gestao_estagios.relatorios.controller.RelatoriosController.Formato;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "spring.datasource.hikari.connection-init-sql=SET TIME ZONE 'UTC'"})
class RelatoriosCoordenacaoRotaIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_relatorios_coord_rota";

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
    @Autowired private JdbcTemplate jdbc;

    private static long insutec, outra, ano, anoOutra, curso, cursoOutra, coordenador;
    private Authentication coordenacao;

    private long usuario(String email, String papel, Long instituicao) {
        long id = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada, alteracao_senha_obrigatoria,
                                     instituicao_id, criado_em, atualizado_em)
                values ('Marta Coordenadora', ?, 'hash', true, true, false, ?, now(), now()) returning id
                """, Long.class, email, instituicao);
        jdbc.update("insert into usuario_papel (usuario_id, papel_id) select ?, id from papel where nome = ?", id, papel);
        return id;
    }

    @BeforeEach
    void preparar() {
        jdbc.update("delete from registo_acesso");
        if (coordenador == 0) {
            insutec = jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
            outra = jdbc.queryForObject("insert into instituicao (nome, sigla) values ('Outra', 'OUT') returning id", Long.class);
            ano = jdbc.queryForObject("""
                    insert into ano_letivo (instituicao_id, designacao, inicio, fim, ativo) values (?, '2026/2027', '2026-10-01', '2027-07-31', true)
                    returning id""", Long.class, insutec);
            anoOutra = jdbc.queryForObject("""
                    insert into ano_letivo (instituicao_id, designacao, inicio, fim, ativo) values (?, '2026/2027', '2026-10-01', '2027-07-31', true)
                    returning id""", Long.class, outra);
            curso = jdbc.queryForObject("insert into curso (instituicao_id, nome) values (?, 'Engenharia Informática') returning id", Long.class, insutec);
            cursoOutra = jdbc.queryForObject("insert into curso (instituicao_id, nome) values (?, 'Direito') returning id", Long.class, outra);
            coordenador = usuario("coord@insutec.ao", "INSTITUICAO", insutec);
        }
        coordenacao = autenticacao(coordenador, "INSTITUICAO");
        SecurityContextHolder.getContext().setAuthentication(coordenacao);
    }

    private ResponseEntity<byte[]> pedir(String tipo, Long anoId, Long cursoId, Formato formato) {
        return controlador.coordenacao(tipo, anoId, cursoId, null, formato, coordenacao);
    }

    @Test
    void semAnoUsaOAtivo() {
        ResponseEntity<byte[]> r = pedir("pauta", null, null, Formato.pdf);

        assertThat(new String(r.getBody(), 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
        assertThat(r.getHeaders().getContentType().toString()).isEqualTo("application/pdf");
        assertThat(r.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
                .startsWith("attachment").contains("Pauta_Consolidada_por_Curso_2026-2027.pdf");
    }

    @Test
    void comCursoNoNomeEExcel() {
        ResponseEntity<byte[]> r = pedir("sem-estagio", ano, curso, Formato.xlsx);

        assertThat(new String(r.getBody(), 0, 2, StandardCharsets.US_ASCII)).isEqualTo("PK");
        assertThat(r.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
                .contains("Estudantes_sem_Estagio_2026-2027_Engenharia_Informatica.xlsx");
    }

    @Test
    void registaEmissao() {
        pedir("mapa", ano, curso, Formato.pdf);
        pedir("mapa", null, null, Formato.xlsx);

        assertThat(jdbc.queryForList("select identificador from registo_acesso where evento = 'RELATORIO_EMITIDO' and usuario_id = ? order by id",
                String.class, coordenador))
                .containsExactly("coordenacao:mapa:" + ano + ":" + curso + ":pdf", "coordenacao:mapa:" + ano + ":todos:xlsx");
    }

    @Test
    void tipoDesconhecido() {
        assertThatThrownBy(() -> pedir("inexistente", null, null, Formato.pdf))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void outraInstituicao() {
        assertThatThrownBy(() -> pedir("pauta", anoOutra, null, Formato.pdf))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Ano letivo não encontrado.");
        assertThatThrownBy(() -> pedir("pauta", ano, cursoOutra, Formato.pdf))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Curso não encontrado.");
    }

    @Test
    void semAnoAtivo() {
        long sem = jdbc.queryForObject("insert into instituicao (nome, sigla) values ('Sem Ano', 'SAN') returning id", Long.class);
        long u = usuario("coord@semano.ao", "INSTITUICAO", sem);
        Authentication a = autenticacao(u, "INSTITUICAO");
        SecurityContextHolder.getContext().setAuthentication(a);

        assertThatThrownBy(() -> controlador.coordenacao("mapa", null, null, null, Formato.pdf, a))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Não há ano letivo ativo. Escolha um ano letivo.");
    }

    @Test
    void soCoordenacao() {
        for (String papel : new String[]{"EMPRESA", "ADMIN", "ORIENTADOR"}) {
            Authentication a = autenticacao(coordenador, papel);
            SecurityContextHolder.getContext().setAuthentication(a);
            assertThatThrownBy(() -> controlador.coordenacao("mapa", null, null, null, Formato.pdf, a))
                    .isInstanceOf(AuthorizationDeniedException.class);
        }
    }

    private ResponseEntity<byte[]> pedirMes(String tipo, String mes, Formato formato) {
        return controlador.coordenacao(tipo, ano, null, mes == null ? null : YearMonth.parse(mes), formato, coordenacao);
    }

    @Test
    void geralPdfComMes() {
        ResponseEntity<byte[]> r = pedirMes("geral", "2026-11", Formato.pdf);

        assertThat(new String(r.getBody(), 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
        assertThat(r.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION)).contains("Relatorio_Geral_de_Acompanhamento_2026-11.pdf");
        assertThat(jdbc.queryForList("select identificador from registo_acesso where evento = 'RELATORIO_EMITIDO'", String.class))
                .containsExactly("coordenacao:geral:" + ano + ":todos:pdf:2026-11");
    }

    @Test
    void geralSemMesUsaOAtual() {
        assertThat(pedirMes("geral", null, Formato.pdf).getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
                .contains("Relatorio_Geral_de_Acompanhamento_2026-12.pdf");
    }

    @Test
    void geralExcel422() {
        assertThatThrownBy(() -> pedirMes("geral", "2026-11", Formato.xlsx))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Este relatório só existe em PDF.");
    }

    @Test
    void mesForaDoAnoEFuturo() {
        assertThatThrownBy(() -> pedirMes("geral", "2026-09", Formato.pdf))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O mês tem de estar dentro do ano letivo.");
        assertThatThrownBy(() -> pedirMes("geral", "2027-01", Formato.pdf))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O mês não pode ser depois do mês atual.");
    }

    @Test
    void mapaIgnoraMes() {
        ResponseEntity<byte[]> r = pedirMes("mapa", "2026-09", Formato.pdf);
        assertThat(r.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION)).contains("Mapa_Geral_de_Estagios_2026-2027.pdf");
        assertThat(jdbc.queryForList("select identificador from registo_acesso where evento = 'RELATORIO_EMITIDO'", String.class))
                .containsExactly("coordenacao:mapa:" + ano + ":todos:pdf");
    }

    @Test
    void estudantesPdfEOrientadoresExcel() {
        assertThat(pedirMes("estudantes", "2026-11", Formato.pdf).getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
                .contains("Relatorio_de_Estudantes_2026-11.pdf");
        assertThatThrownBy(() -> pedirMes("estudantes", "2026-11", Formato.xlsx)).isInstanceOf(RegraNegocioException.class);
        ResponseEntity<byte[]> r = pedirMes("orientadores", "2026-11", Formato.xlsx);
        assertThat(new String(r.getBody(), 0, 2, StandardCharsets.US_ASCII)).isEqualTo("PK");
        assertThat(r.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION)).contains("Relatorio_de_Professores_Orientadores_2026-11.xlsx");
    }
}
