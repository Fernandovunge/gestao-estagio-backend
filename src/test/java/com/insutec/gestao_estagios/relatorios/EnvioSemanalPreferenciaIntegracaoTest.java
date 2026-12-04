package com.insutec.gestao_estagios.relatorios;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.relatorios.controller.RelatoriosController;
import com.insutec.gestao_estagios.relatorios.dto.EnvioSemanalRequest;
import com.insutec.gestao_estagios.relatorios.dto.EnvioSemanalResponse;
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

import java.util.List;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "spring.datasource.hikari.connection-init-sql=SET TIME ZONE 'UTC'"})
class EnvioSemanalPreferenciaIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_relatorios_pref";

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
        jdbc.update("update empresa set relatorio_semanal = true");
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
    void porOmissaoLigado() {
        EnvioSemanalResponse r = controlador.envioSemanal(empresa);

        assertThat(r.ligado()).isTrue();
        assertThat(r.email()).isEqualTo("rh@kianda.ao");
    }

    @Test
    void desligaEVolta() {
        assertThat(controlador.mudarEnvioSemanal(new EnvioSemanalRequest(false), empresa).ligado()).isFalse();
        assertThat(controlador.envioSemanal(empresa).ligado()).isFalse();
        assertThat(controlador.mudarEnvioSemanal(new EnvioSemanalRequest(true), empresa).ligado()).isTrue();
        assertThat(controlador.envioSemanal(empresa).ligado()).isTrue();
    }

    @Test
    void soEmpresa() {
        Authentication outro = autenticacao(responsavel, "ESTUDANTE");
        SecurityContextHolder.getContext().setAuthentication(outro);
        assertThatThrownBy(() -> controlador.envioSemanal(outro)).isInstanceOf(AuthorizationDeniedException.class);
        assertThatThrownBy(() -> controlador.mudarEnvioSemanal(new EnvioSemanalRequest(false), outro))
                .isInstanceOf(AuthorizationDeniedException.class);
    }

    private long aviso(String referencia, String estadoEmail) {
        return jdbc.queryForObject("""
                insert into notificacao (destinatario_id, tipo, titulo, mensagem, referencia, criada_em, email_estado)
                values (?, 'RELATORIO_SEMANAL', 'Relatório semanal', 'Segue por email.', ?, now(), ?) returning id
                """, Long.class, responsavel, referencia, estadoEmail);
    }

    @Test
    void desligarRetiraOEmailAindaNaFila() {
        long empresaId = jdbc.queryForObject("select id from empresa where usuario_responsavel_id = ?", Long.class, responsavel);
        jdbc.update("delete from notificacao where tipo = 'RELATORIO_SEMANAL'");
        long naFila = aviso("relatorio-semanal:" + empresaId + ":2026-11-23", "PENDENTE");
        long jaEnviado = aviso("relatorio-semanal:" + empresaId + ":2026-11-16", "ENVIADO");
        long deOutra = aviso("relatorio-semanal:" + (empresaId + 1000) + ":2026-11-23", "PENDENTE");

        controlador.mudarEnvioSemanal(new EnvioSemanalRequest(false), empresa);

        List<Long> restantes = jdbc.queryForList("select id from notificacao where tipo = 'RELATORIO_SEMANAL'", Long.class);
        assertThat(restantes).containsExactlyInAnyOrder(jaEnviado, deOutra).doesNotContain(naFila);
    }
}
