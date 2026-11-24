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

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

/** Cálculo de um mês do histórico do ADMIN; relógio fixo em 2026-11-24 10:00 UTC, sessão da base em UTC. */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "spring.datasource.hikari.connection-init-sql=SET TIME ZONE 'UTC'"})
class CalculoMesIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_historico_calculo";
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

    @Autowired private CalculoMes calculo;
    @Autowired private JdbcTemplate jdbc;

    private static Timestamp t(String instante) {
        return Timestamp.from(Instant.parse(instante));
    }

    private long conta(String email, String criada, String... papeis) {
        Long id = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, criado_em, atualizado_em)
                values (?, ?, 'hash', true, true, false, ?, ?) returning id
                """, Long.class, "Conta " + email, email, t(criada), t(criada));
        for (String papel : papeis) {
            jdbc.update("insert into usuario_papel (usuario_id, papel_id) select ?, id from papel where nome = ?", id, papel);
        }
        return id;
    }

    private void empresa(String nome, String criada, String aprovada) {
        jdbc.update("""
                insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa, criado_em, atualizado_em, aprovada_em)
                values (?, ?, ?, ?, true, ?, ?, ?)
                """, nome, "NIF-" + nome, nome.toLowerCase() + "@x.ao", aprovada == null ? "PENDENTE" : "APROVADA",
                t(criada), t(criada), aprovada == null ? null : t(aprovada));
    }

    private void acesso(String evento, String quando) {
        jdbc.update("insert into registo_acesso (identificador, evento, criado_em) values ('x@x.ao', ?, ?)", evento, t(quando));
    }

    private void aviso(long para, String estado, String criada) {
        jdbc.update("""
                insert into notificacao (destinatario_id, tipo, titulo, mensagem, criada_em, email_estado, email_tentativas)
                values (?, 'REGISTO_DEVOLVIDO', 'Registo devolvido', 'm', ?, ?, 1)
                """, para, t(criada), estado);
    }

    @BeforeEach
    void limpar() {
        jdbc.update("delete from notificacao"); jdbc.update("delete from registo_acesso");
        jdbc.update("delete from empresa"); jdbc.update("delete from usuario_papel"); jdbc.update("delete from usuario");
    }

    @Test
    void contaNaFronteiraDoMesContaPeloDiaDeLuanda() {
        conta("a@x.ao", "2026-10-31T22:30:00Z", "ESTUDANTE"); // 23:30 de 31/10 em Luanda
        assertThat(calculo.calcular(YearMonth.of(2026, 10), AGORA).contasEstudantes()).isEqualTo(1);
        assertThat(calculo.calcular(YearMonth.of(2026, 11), AGORA).contasEstudantes()).isZero();
    }

    @Test
    void cadaContaContaUmaVezPelaPrioridadeDoPapel() {
        conta("e@x.ao", "2026-10-05T10:00:00Z", "ESTUDANTE", "SUPERVISOR");
        conta("emp@x.ao", "2026-10-05T10:00:00Z", "EMPRESA");
        conta("sup@x.ao", "2026-10-05T10:00:00Z", "SUPERVISOR");
        conta("ori@x.ao", "2026-10-05T10:00:00Z", "ORIENTADOR");
        conta("adm@x.ao", "2026-10-05T10:00:00Z", "ADMIN");
        MesHistorico m = calculo.calcular(YearMonth.of(2026, 10), AGORA);
        assertThat(m.contasEstudantes()).isEqualTo(1);
        assertThat(m.contasEmpresas()).isEqualTo(2);
        assertThat(m.contasOutras()).isEqualTo(2);
    }

    @Test
    void empresasRegistadasAprovadasESomaDosDias() {
        empresa("Nova", "2026-10-01T00:00:00Z", "2026-10-03T12:00:00Z");
        empresa("Velha", "2026-09-30T00:00:00Z", "2026-10-01T00:00:00Z");
        MesHistorico m = calculo.calcular(YearMonth.of(2026, 10), AGORA);
        assertThat(m.empresasRegistadas()).isEqualTo(1);
        assertThat(m.empresasAprovadas()).isEqualTo(2);
        assertThat(m.diasAprovacaoSoma()).isEqualByComparingTo(new BigDecimal("3.50"));
    }

    @Test
    void acessosEEmailsDoMes() {
        long id = conta("a@x.ao", "2026-09-01T10:00:00Z", "ADMIN");
        for (int i = 0; i < 3; i++) acesso("LOGIN_SUCESSO", "2026-10-10T10:00:00Z");
        acesso("LOGIN_SENHA_ERRADA", "2026-10-10T10:00:00Z");
        acesso("LOGIN_SENHA_ERRADA", "2026-10-11T10:00:00Z");
        acesso("LOGIN_BLOQUEADO", "2026-10-11T10:00:00Z");
        acesso("BLOQUEIO_ATIVADO", "2026-10-11T10:00:00Z");
        acesso("LOGIN_SUCESSO", "2026-11-01T10:00:00Z"); // novembro
        aviso(id, "ENVIADO", "2026-10-02T10:00:00Z");
        aviso(id, "ENVIADO", "2026-10-03T10:00:00Z");
        aviso(id, "FALHOU", "2026-10-04T10:00:00Z");
        aviso(id, "PENDENTE", "2026-10-05T10:00:00Z");
        MesHistorico m = calculo.calcular(YearMonth.of(2026, 10), AGORA);
        assertThat(m.entradas()).isEqualTo(3);
        assertThat(m.falhasLogin()).isEqualTo(3);
        assertThat(m.bloqueios()).isEqualTo(1);
        assertThat(m.emailsEnviados()).isEqualTo(2);
        assertThat(m.emailsFalhados()).isEqualTo(1);
    }

    @Test
    void mesAlemDaRetencaoVemNulo() {
        conta("a@x.ao", "2026-05-10T10:00:00Z", "ESTUDANTE");
        MesHistorico maio = calculo.calcular(YearMonth.of(2026, 5), AGORA);
        assertThat(maio.contasEstudantes()).isEqualTo(1);
        assertThat(maio.empresasRegistadas()).isZero();
        assertThat(maio.entradas()).isNull();
        assertThat(maio.falhasLogin()).isNull();
        assertThat(maio.bloqueios()).isNull();
        assertThat(maio.emailsEnviados()).isNull();
        assertThat(maio.emailsFalhados()).isNull();

        MesHistorico agosto = calculo.calcular(YearMonth.of(2026, 8), AGORA);
        assertThat(agosto.entradas()).isZero();
        assertThat(agosto.falhasLogin()).isZero();
        assertThat(agosto.emailsEnviados()).isNull();
    }
}
