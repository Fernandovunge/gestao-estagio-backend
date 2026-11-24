package com.insutec.gestao_estagios.painel.historico;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.painel.controller.PainelController;
import com.insutec.gestao_estagios.painel.dto.HistoricoAdminResponse;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.server.ResponseStatusException;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Rota do histórico do ADMIN; relógio fixo em 2026-11-24 10:00 UTC. */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "spring.datasource.hikari.connection-init-sql=SET TIME ZONE 'UTC'"})
class HistoricoAdminIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_historico_rota";
    static final Instant AGORA = Instant.parse("2026-11-24T10:00:00Z");

    @TestConfiguration
    static class RelogioFixo {
        @Bean
        @Primary
        Clock relogioFixo() {
            return Clock.fixed(AGORA, ZoneOffset.UTC);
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

    @Autowired private PainelController controlador;
    @Autowired private HistoricoMensalJob job;
    @Autowired private JdbcTemplate jdbc;

    private static Timestamp t(String instante) {
        return Timestamp.from(Instant.parse(instante));
    }

    private long conta(String email, String papel, String criada) {
        Long id = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, criado_em, atualizado_em)
                values (?, ?, 'hash', true, true, false, ?, ?) returning id
                """, Long.class, "Conta " + email, email, t(criada), t(criada));
        jdbc.update("insert into usuario_papel (usuario_id, papel_id) select ?, id from papel where nome = ?", id, papel);
        return id;
    }

    private void empresa(String nome, String criada, String aprovada) {
        jdbc.update("""
                insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa, criado_em, atualizado_em, aprovada_em)
                values (?, ?, ?, 'APROVADA', true, ?, ?, ?)
                """, nome, "NIF-" + nome, nome.toLowerCase() + "@x.ao", t(criada), t(criada), t(aprovada));
    }

    private void aviso(long para, String estado, String criada) {
        jdbc.update("""
                insert into notificacao (destinatario_id, tipo, titulo, mensagem, criada_em, email_estado, email_tentativas)
                values (?, 'REGISTO_DEVOLVIDO', 'Registo devolvido', 'm', ?, ?, 1)
                """, para, t(criada), estado);
    }

    private void acesso(String evento, String quando) {
        jdbc.update("insert into registo_acesso (identificador, evento, criado_em) values ('x@x.ao', ?, ?)", evento, t(quando));
    }

    private long admin;

    @BeforeEach
    void preparar() {
        jdbc.update("delete from historico_mes"); jdbc.update("delete from notificacao"); jdbc.update("delete from registo_acesso");
        jdbc.update("delete from empresa"); jdbc.update("delete from usuario_papel"); jdbc.update("delete from usuario");
        admin = conta("admin@x.ao", "ADMIN", "2026-10-02T10:00:00Z");
        SecurityContextHolder.getContext().setAuthentication(autenticacao(admin, "ADMIN"));
    }

    @AfterEach
    void sair() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void devolveOsMesesPorOrdemComOCorrenteCalculadoAgora() {
        job.gravarEmFalta();
        conta("hoje@x.ao", "ESTUDANTE", "2026-11-24T09:00:00Z");
        HistoricoAdminResponse h = controlador.historico(6);
        assertThat(h.meses()).extracting(HistoricoAdminResponse.Mes::mes)
                .containsExactly("2026-06", "2026-07", "2026-08", "2026-09", "2026-10", "2026-11");
        HistoricoAdminResponse.Mes novembro = h.meses().get(5);
        assertThat(novembro.fechado()).isFalse();
        assertThat(novembro.contas().estudantes()).isEqualTo(1);
        assertThat(h.meses().get(4).fechado()).isTrue();
        assertThat(h.meses().get(4).contas().outras()).isEqualTo(1);
    }

    @Test
    void mesSemLinhaVemComGruposNulos() {
        job.gravarEmFalta();
        HistoricoAdminResponse.Mes junho = controlador.historico(6).meses().get(0);
        assertThat(junho.fechado()).isTrue();
        assertThat(junho.contas()).isNull();
        assertThat(junho.empresas()).isNull();
        assertThat(junho.entradas()).isNull();
        assertThat(junho.emailsEnviados()).isNull();
    }

    @Test
    void resumoSomaSoOsNaoNulosECalculaMediasEPercentagens() {
        empresa("Nova", "2026-10-01T00:00:00Z", "2026-10-03T12:00:00Z");
        empresa("Velha", "2026-09-30T00:00:00Z", "2026-10-01T00:00:00Z");
        aviso(admin, "ENVIADO", "2026-10-05T10:00:00Z");
        aviso(admin, "ENVIADO", "2026-11-05T10:00:00Z");
        aviso(admin, "FALHOU", "2026-11-06T10:00:00Z");
        acesso("LOGIN_SENHA_ERRADA", "2026-10-10T10:00:00Z");
        acesso("LOGIN_SENHA_ERRADA", "2026-11-10T10:00:00Z");
        acesso("LOGIN_SENHA_ERRADA", "2026-11-10T11:00:00Z");
        acesso("BLOQUEIO_ATIVADO", "2026-11-10T11:00:00Z");
        acesso("LOGIN_SUCESSO", "2026-11-10T12:00:00Z");
        job.gravarEmFalta();
        HistoricoAdminResponse.Resumo r = controlador.historico(6).resumo();
        assertThat(r.empresasAprovadas()).isEqualTo(2);
        assertThat(r.diasMediosAprovacao()).isEqualTo(1.8);
        assertThat(r.emailsEnviados()).isEqualTo(2);
        assertThat(r.emailsFalhados()).isEqualTo(1);
        assertThat(r.percentagemFalhados()).isEqualTo(33.3);
        assertThat(r.falhasLogin()).isEqualTo(3);
        assertThat(r.entradas()).isEqualTo(1);
        assertThat(r.bloqueios()).isEqualTo(1);
        assertThat(r.mesPicoFalhas().mes()).isEqualTo("2026-11");
        assertThat(r.mesPicoFalhas().falhas()).isEqualTo(2);
        assertThat(r.mesPicoFalhas().bloqueios()).isEqualTo(1);
    }

    @Test
    void semEmailsAPercentagemENulaESemFalhasNaoHaPico() {
        job.gravarEmFalta();
        HistoricoAdminResponse.Resumo r = controlador.historico(6).resumo();
        assertThat(r.percentagemFalhados()).isNull();
        assertThat(r.diasMediosAprovacao()).isNull();
        assertThat(r.mesPicoFalhas()).isNull();
        assertThat(r.contasNovas()).isEqualTo(1);
    }

    @Test
    void periodoAnteriorENuloSemContasAntes() {
        assertThat(controlador.historico(6).resumo().contasPeriodoAnterior()).isNull();
    }

    @Test
    void periodoAnteriorContaOsMesesAnteriores() {
        conta("velha@x.ao", "ESTUDANTE", "2026-03-10T10:00:00Z"); // período anterior: dez/2025 a mai/2026
        conta("antiga@x.ao", "ESTUDANTE", "2025-11-10T10:00:00Z"); // antes do período anterior
        HistoricoAdminResponse.Resumo r = controlador.historico(6).resumo();
        assertThat(r.contasPeriodoAnterior()).isEqualTo(1);
        assertThat(r.contasNovas()).isEqualTo(1);
    }

    @Test
    void guardadoDesdeEOPrimeiroMesCompleto() {
        assertThat(controlador.historico(6).guardadoDesde()).isNull();
        conta("velha@x.ao", "ESTUDANTE", "2026-04-10T10:00:00Z");
        job.gravarEmFalta();
        assertThat(controlador.historico(6).guardadoDesde()).isEqualTo("2026-09");
    }

    @Test
    void mesesInvalidoDa400() {
        assertThatThrownBy(() -> controlador.historico(7))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getReason()).isEqualTo("O período tem de ser 6, 12 ou 24 meses.");
                });
    }

    @Test
    void soAdminAcede() {
        SecurityContextHolder.getContext().setAuthentication(autenticacao(admin, "INSTITUICAO"));
        assertThatThrownBy(() -> controlador.historico(12)).isInstanceOf(AuthorizationDeniedException.class);
    }
}
