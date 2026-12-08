package com.insutec.gestao_estagios.relatorios;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.relatorios.controller.RelatoriosController;
import com.insutec.gestao_estagios.relatorios.controller.RelatoriosController.Formato;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa;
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
import java.time.LocalDate;
import java.time.ZoneOffset;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "spring.datasource.hikari.connection-init-sql=SET TIME ZONE 'UTC'"})
class RelatoriosEmpresaIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_relatorios_rota";

    @TestConfiguration
    static class RelogioFixo {
        @Bean
        @Primary
        Clock relogioFixo() {
            return Clock.fixed(Instant.parse("2026-11-30T06:00:00Z"), ZoneOffset.UTC);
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

    private Authentication empresa;
    private long responsavel;

    @BeforeEach
    void preparar() {
        jdbc.update("delete from registo_acesso");
        Long existente = jdbc.query("select usuario_responsavel_id from empresa where nome = 'Kianda Tech'",
                rs -> rs.next() ? rs.getLong(1) : null);
        if (existente == null) {
            responsavel = jdbc.queryForObject("""
                    insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada, alteracao_senha_obrigatoria,
                                         criado_em, atualizado_em)
                    values ('Responsável', 'rh@kianda.ao', 'hash', true, true, false, now(), now()) returning id
                    """, Long.class);
            jdbc.update("insert into usuario_papel (usuario_id, papel_id) select ?, id from papel where nome = 'EMPRESA'", responsavel);
            jdbc.update("""
                    insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa, usuario_responsavel_id, criado_em, atualizado_em)
                    values ('Kianda Tech', '5417089321', 'rh@kianda.ao', 'APROVADA', true, ?, now(), now())
                    """, responsavel);
        } else {
            responsavel = existente;
        }
        empresa = autenticacao(responsavel, "EMPRESA");
        SecurityContextHolder.getContext().setAuthentication(empresa);
    }

    @Test
    void descarregaPdf() {
        ResponseEntity<byte[]> r = controlador.empresa(LocalDate.parse("2026-11-23"), LocalDate.parse("2026-11-29"), Formato.pdf, empresa);

        assertThat(new String(r.getBody(), 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
        assertThat(r.getHeaders().getContentType().toString()).isEqualTo("application/pdf");
        assertThat(r.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
                .startsWith("attachment").contains("Relatorio_Kianda_Tech_2026-11-23_2026-11-29.pdf");
        assertThat(jdbc.queryForObject("select count(*) from registo_acesso where evento = 'RELATORIO_EMITIDO' and usuario_id = ?",
                Integer.class, responsavel)).isEqualTo(1);
    }

    @Test
    void descarregaXlsx() {
        ResponseEntity<byte[]> r = controlador.empresa(LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-30"), Formato.xlsx, empresa);

        assertThat(r.getHeaders().getContentType().toString())
                .isEqualTo("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        assertThat(new String(r.getBody(), 0, 2, StandardCharsets.US_ASCII)).isEqualTo("PK");
    }

    @Test
    void estatisticasDevolvemOsDadosDoRelatorioSemRegistarEmissao() {
        RelatorioEmpresa r = controlador.estatisticas(LocalDate.parse("2026-11-23"), LocalDate.parse("2026-11-29"), empresa);

        assertThat(r.nomeEmpresa()).isEqualTo("Kianda Tech");
        assertThat(r.de()).isEqualTo(LocalDate.parse("2026-11-23"));
        assertThat(r.ate()).isEqualTo(LocalDate.parse("2026-11-29"));
        assertThat(r.sintese()).isNotNull();
        assertThat(r.movimento()).extracting(RelatorioEmpresa.LinhaMovimento::indicador)
                .startsWith("Candidaturas recebidas", "Estágios iniciados", "Estágios concluídos", "Estágios interrompidos");
        assertThat(jdbc.queryForObject("select count(*) from registo_acesso where usuario_id = ?", Integer.class, responsavel)).isZero();
    }

    @Test
    void estatisticasValidamOPeriodoESoParaEmpresa() {
        assertThatThrownBy(() -> controlador.estatisticas(LocalDate.parse("2026-11-29"), LocalDate.parse("2026-11-23"), empresa))
                .isInstanceOf(RegraNegocioException.class).hasMessage("A data de início tem de ser anterior ou igual à data de fim.");
        Authentication outro = autenticacao(responsavel, "SUPERVISOR");
        SecurityContextHolder.getContext().setAuthentication(outro);
        assertThatThrownBy(() -> controlador.estatisticas(LocalDate.parse("2026-11-23"), LocalDate.parse("2026-11-29"), outro))
                .isInstanceOf(AuthorizationDeniedException.class);
    }

    @Test
    void periodoInvalido() {
        assertThatThrownBy(() -> controlador.empresa(LocalDate.parse("2026-11-29"), LocalDate.parse("2026-11-23"), Formato.pdf, empresa))
                .isInstanceOf(RegraNegocioException.class).hasMessage("A data de início tem de ser anterior ou igual à data de fim.");
        assertThatThrownBy(() -> controlador.empresa(LocalDate.parse("2025-11-01"), LocalDate.parse("2026-11-29"), Formato.pdf, empresa))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O período não pode passar de um ano.");
        assertThatThrownBy(() -> controlador.empresa(LocalDate.parse("2026-11-23"), LocalDate.parse("2026-12-01"), Formato.pdf, empresa))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O período não pode terminar depois de hoje.");
    }

    @Test
    void soEmpresa() {
        for (String papel : new String[]{"SUPERVISOR", "INSTITUICAO"}) {
            Authentication outro = autenticacao(responsavel, papel);
            SecurityContextHolder.getContext().setAuthentication(outro);
            assertThatThrownBy(() -> controlador.empresa(LocalDate.parse("2026-11-23"), LocalDate.parse("2026-11-29"), Formato.pdf, outro))
                    .isInstanceOf(AuthorizationDeniedException.class);
        }
    }
}
