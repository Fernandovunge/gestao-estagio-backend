package com.insutec.gestao_estagios.painel.historico;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Gravação dos meses fechados do histórico; relógio fixo em 2026-11-24 10:00 UTC. */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "spring.datasource.hikari.connection-init-sql=SET TIME ZONE 'UTC'"})
class HistoricoMensalIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_historico_job";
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

    @Autowired private HistoricoMensalJob job;
    @Autowired private HistoricoMesRepository repositorio;
    @Autowired private JdbcTemplate jdbc;

    private void conta(String email, String criada) {
        Timestamp t = Timestamp.from(Instant.parse(criada));
        Long id = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, criado_em, atualizado_em)
                values (?, ?, 'hash', true, true, false, ?, ?) returning id
                """, Long.class, "Conta " + email, email, t, t);
        jdbc.update("insert into usuario_papel (usuario_id, papel_id) select ?, id from papel where nome = 'ESTUDANTE'", id);
    }

    @BeforeEach
    void limpar() {
        jdbc.update("delete from historico_mes");
        jdbc.update("delete from usuario_papel"); jdbc.update("delete from usuario");
    }

    @Test
    void gravaDoMesDaPrimeiraContaAteAoMesAnterior() {
        conta("a@x.ao", "2026-08-15T10:00:00Z");
        assertThat(job.gravarEmFalta()).isEqualTo(3);
        List<MesHistorico> meses = repositorio.entre(YearMonth.of(2026, 1), YearMonth.of(2026, 12));
        assertThat(meses).extracting(MesHistorico::mes)
                .containsExactly(YearMonth.of(2026, 8), YearMonth.of(2026, 9), YearMonth.of(2026, 10));
        assertThat(meses.get(0).contasEstudantes()).isEqualTo(1);
    }

    @Test
    void naoReescreveUmMesGuardado() {
        conta("a@x.ao", "2026-08-15T10:00:00Z");
        job.gravarEmFalta();
        conta("b@x.ao", "2026-09-15T10:00:00Z");
        assertThat(job.gravarEmFalta()).isZero();
        MesHistorico setembro = repositorio.entre(YearMonth.of(2026, 9), YearMonth.of(2026, 9)).get(0);
        assertThat(setembro.contasEstudantes()).isZero();
    }

    @Test
    void baseSemContasNaoGravaNada() {
        assertThat(job.gravarEmFalta()).isZero();
        assertThat(repositorio.primeiroCompleto()).isEmpty();
    }

    @Test
    void primeiroCompletoIgnoraMesesComNulos() {
        conta("a@x.ao", "2026-04-10T10:00:00Z");
        job.gravarEmFalta();
        assertThat(repositorio.primeiroCompleto()).contains(YearMonth.of(2026, 9));
        MesHistorico abril = repositorio.entre(YearMonth.of(2026, 4), YearMonth.of(2026, 4)).get(0);
        assertThat(abril.entradas()).isNull();
        assertThat(abril.emailsEnviados()).isNull();
    }
}
