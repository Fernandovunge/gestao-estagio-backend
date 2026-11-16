package com.insutec.gestao_estagios.painel;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.painel.dto.EmailFalhadoResponse;
import com.insutec.gestao_estagios.painel.dto.PainelAdminResponse;
import com.insutec.gestao_estagios.painel.service.PainelAdminService;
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
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Resumo do painel do ADMIN sobre uma base vazia e um relógio fixo (2026-11-04 10:00 UTC = 11:00 em Luanda).
 * Os dias das séries vão de 29/10 a 04/11 (dias de Luanda).
 */
// A sessão da base em UTC, como num servidor real (Docker, nuvem): os dias de Luanda não podem depender do fuso da máquina.
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "spring.datasource.hikari.connection-init-sql=SET TIME ZONE 'UTC'"})
class PainelAdminIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_painel_admin";
    static final Instant AGORA = Instant.parse("2026-11-04T10:00:00Z");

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

    @Autowired private PainelAdminService servico;
    @Autowired private JdbcTemplate jdbc;

    private static Timestamp t(String instante) {
        return Timestamp.from(Instant.parse(instante));
    }

    private long conta(String email, String papel, boolean ativa, String criada) {
        Long id = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, criado_em, atualizado_em)
                values (?, ?, 'hash', ?, true, false, ?, ?) returning id
                """, Long.class, "Conta " + email, email, ativa, t(criada), t(criada));
        jdbc.update("insert into usuario_papel (usuario_id, papel_id) select ?, id from papel where nome = ?", id, papel);
        return id;
    }

    private void empresa(String nome, String estado, boolean ativa, String criada, String aprovada) {
        jdbc.update("""
                insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa, criado_em, atualizado_em, aprovada_em)
                values (?, ?, ?, ?, ?, ?, ?, ?)
                """, nome, "NIF-" + nome, nome.toLowerCase() + "@x.ao", estado, ativa, t(criada), t(criada),
                aprovada == null ? null : t(aprovada));
    }

    private void acesso(String evento, String quando) {
        jdbc.update("insert into registo_acesso (identificador, evento, criado_em) values ('x@x.ao', ?, ?)", evento, t(quando));
    }

    private void aviso(long para, String estado, String criada) {
        jdbc.update("""
                insert into notificacao (destinatario_id, tipo, titulo, mensagem, criada_em, email_estado, email_tentativas)
                values (?, 'REGISTO_DEVOLVIDO', 'Registo devolvido', 'm', ?, ?, 3)
                """, para, t(criada), estado);
    }

    private long admin;

    @BeforeEach
    void preparar() {
        jdbc.update("delete from falha_sistema");
        jdbc.update("delete from notificacao"); jdbc.update("delete from registo_acesso"); jdbc.update("delete from tentativa_login");
        jdbc.update("delete from empresa"); jdbc.update("delete from usuario_papel"); jdbc.update("delete from usuario");

        admin = conta("admin@x.ao", "ADMIN", true, "2026-10-01T10:00:00Z");
        conta("coord@x.ao", "INSTITUICAO", true, "2026-11-04T09:00:00Z");
        conta("antigo@x.ao", "ESTUDANTE", false, "2026-10-01T10:00:00Z");

        empresa("Antiga", "PENDENTE", false, "2026-11-01T09:00:00Z", null);
        empresa("Madrugada", "PENDENTE", false, "2026-11-03T23:30:00Z", null); // 04/11 00:30 em Luanda
        empresa("Aprovada", "APROVADA", true, "2026-10-30T10:00:00Z", "2026-11-02T10:00:00Z");
        empresa("Desativada", "APROVADA", false, "2026-10-01T10:00:00Z", "2026-10-02T10:00:00Z");
        empresa("Rejeitada", "REJEITADA", false, "2026-10-01T10:00:00Z", null);
        empresa("Externa", "EXTERNA", true, "2026-10-01T10:00:00Z", null);

        acesso("LOGIN_SENHA_ERRADA", "2026-11-04T09:30:00Z");
        acesso("LOGIN_SENHA_ERRADA", "2026-11-04T09:30:00Z");
        acesso("LOGIN_SENHA_ERRADA", "2026-11-04T09:30:00Z");
        acesso("LOGIN_IDENTIFICADOR_DESCONHECIDO", "2026-11-03T12:10:00Z");
        acesso("LOGIN_SENHA_ERRADA", "2026-11-03T09:00:00Z");   // fora das 24 h, dia 03/11
        acesso("LOGIN_SENHA_ERRADA", "2026-11-02T23:30:00Z");   // 03/11 00:30 em Luanda
        acesso("BLOQUEIO_ATIVADO", "2026-11-04T09:31:00Z");
        acesso("LIMITE_IP", "2026-11-04T08:00:00Z");
        acesso("LOGIN_SUCESSO", "2026-11-04T09:40:00Z");

        jdbc.update("insert into tentativa_login (identificador, falhas, ultima_falha, bloqueado_ate) values ('coord@x.ao', 0, ?, ?)",
                t("2026-11-04T09:31:00Z"), t("2026-11-04T10:15:00Z"));

        aviso(admin, "ENVIADO", "2026-11-03T08:00:00Z");
        aviso(admin, "FALHOU", "2026-11-02T08:00:00Z");
        aviso(admin, "FALHOU", "2026-10-20T08:00:00Z");
        aviso(admin, "PENDENTE", "2026-11-04T09:59:00Z");
    }

    @Test
    void falhasEmAbertoContaSoAsAbertas() {
        jdbc.update("""
                insert into falha_sistema (tipo, chave, descricao, mensagem, primeira_em, ultima_em, resolvida_em)
                values ('IA_LOTE', 'lote', 'd', 'm', now(), now(), null),
                       ('EMAIL', 'notificacao:1', 'd', 'm', now(), now(), null),
                       ('EMAIL', 'notificacao:2', 'd', 'm', now(), now(), now())
                """);

        assertThat(servico.resumo().falhasEmAberto()).isEqualTo(2);
    }

    @Test
    void empresas() {
        PainelAdminResponse.Empresas e = servico.resumo().empresas();

        assertThat(e.porAprovar()).isEqualTo(2);
        assertThat(e.ativas()).isEqualTo(1);
        assertThat(e.desativadas()).isEqualTo(1);
        assertThat(e.rejeitadas()).isEqualTo(1);
        assertThat(e.externas()).isEqualTo(1);
        assertThat(e.maisAntiga().nome()).isEqualTo("Antiga");
        assertThat(e.maisAntiga().desde()).isEqualTo(Instant.parse("2026-11-01T09:00:00Z"));
        assertThat(e.porAprovarUltimos7Dias()).containsExactly(0L, 1L, 1L, 2L, 1L, 1L, 2L);
    }

    @Test
    void contas() {
        PainelAdminResponse.Contas c = servico.resumo().contas();

        assertThat(c.ativas()).isEqualTo(2);
        assertThat(c.inativas()).isEqualTo(1);
        assertThat(c.adminsAtivos()).isEqualTo(1);
        assertThat(c.ativasPorPapel()).containsEntry("ADMIN", 1L).containsEntry("INSTITUICAO", 1L).doesNotContainKey("ESTUDANTE");
        assertThat(c.novasEstaSemana()).isEqualTo(1);
        assertThat(c.bloqueadasAgora()).isEqualTo(1);
        assertThat(c.ativasUltimos7Dias()).containsExactly(1L, 1L, 1L, 1L, 1L, 1L, 2L);
    }

    @Test
    void acessosComDiasDeLuanda() {
        PainelAdminResponse.Acessos a = servico.resumo().acessos();

        assertThat(a.falhas24h()).isEqualTo(4);
        assertThat(a.bloqueios24h()).isEqualTo(1);
        assertThat(a.limitesIp24h()).isEqualTo(1);
        assertThat(a.falhasPorDia7Dias()).containsExactly(0L, 0L, 0L, 0L, 0L, 3L, 3L);
        assertThat(a.mediaFalhasDiaria7Dias()).isEqualTo(6.0 / 7, org.assertj.core.data.Offset.offset(0.001));
        assertThat(a.falhasPorHora24h()).hasSize(24);
        assertThat(a.falhasPorHora24h().get(2)).isEqualTo(1L);
        assertThat(a.falhasPorHora24h().get(23)).isEqualTo(3L);
        assertThat(a.falhasPorHora24h().stream().mapToLong(Long::longValue).sum()).isEqualTo(4);
    }

    @Test
    void emailENosTestesDesligado() {
        PainelAdminResponse.Email e = servico.resumo().email();

        assertThat(e.ligado()).isFalse();
        assertThat(e.enviados7Dias()).isEqualTo(1);
        assertThat(e.falhados7Dias()).isEqualTo(1);
        assertThat(e.naFila()).isEqualTo(1);
        assertThat(e.ultimoEnvio()).isEqualTo(Instant.parse("2026-11-03T08:00:00Z"));
        assertThat(servico.resumo().ia()).isNotNull();
    }

    @Test
    void emailsFalhadosSoDosSeteDias() {
        List<EmailFalhadoResponse> l = servico.emailsFalhados();

        assertThat(l).singleElement().satisfies(f -> {
            assertThat(f.para()).isEqualTo("admin@x.ao");
            assertThat(f.criadaEm()).isEqualTo(Instant.parse("2026-11-02T08:00:00Z"));
            assertThat(f.tentativas()).isEqualTo((short) 3);
        });
    }
}
