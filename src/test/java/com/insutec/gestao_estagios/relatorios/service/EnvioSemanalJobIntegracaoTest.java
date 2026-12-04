package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.notificacao.service.EnvioEmail;
import com.insutec.gestao_estagios.notificacao.service.NotificacaoService;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

/** O trabalho semanal: segunda-feira 2026-11-30, 07:00 em Luanda; semana de 23 a 29 nov. */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "spring.datasource.hikari.connection-init-sql=SET TIME ZONE 'UTC'"})
class EnvioSemanalJobIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_relatorio_semanal";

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

    @Autowired private EnvioSemanalJob job;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private EnvioEmail envio;
    @MockitoSpyBean private NotificacaoService notificacoes;

    private static DadosRelatorios d;
    private long inst;
    private long curso;

    @BeforeEach
    void preparar() {
        jdbc.update("delete from notificacao");
        jdbc.update("delete from falha_sistema");
        jdbc.update("delete from estagio_historico");
        jdbc.update("delete from estagio");
        jdbc.update("delete from historico_candidatura");
        jdbc.update("delete from candidatura");
        jdbc.update("delete from vaga");
        jdbc.update("delete from supervisor");
        jdbc.update("delete from empresa where tipo is distinct from 'INTERNA'");
        when(envio.ligado()).thenReturn(true);
        doCallRealMethod().when(notificacoes).notificar(any(), any());
        if (d == null) {
            d = new DadosRelatorios(jdbc);
        }
        inst = d.insutec();
        curso = d.curso(inst, "Informática " + System.nanoTime());
    }

    private long comEstagio(String nome, String estado) {
        long e = d.empresa(nome);
        long est = d.estudante(inst, curso, "Estudante de " + nome);
        long v = d.vaga(e, "Vaga", "2026-10-01T08:00:00Z", 1);
        jdbc.update("update vaga set estado = 'ENCERRADA' where id = ?", v);
        long c = d.candidatura(est, v, "2026-10-02T08:00:00Z", "CONFIRMADA");
        return d.estagio(est, e, v, c, null, estado, "2026-11-02", "2027-01-29", estado.equals("EM_PREPARACAO") ? null : "2026-11-02");
    }

    private long empresaDe(long estagio) {
        return jdbc.queryForObject("select empresa_id from estagio where id = ?", Long.class, estagio);
    }

    private List<Map<String, Object>> avisos() {
        return jdbc.queryForList("select destinatario_id, referencia, email_estado, titulo, mensagem, link from notificacao where tipo = 'RELATORIO_SEMANAL'");
    }

    @Test
    void enviaAQuemTemProcessos() {
        long e = empresaDe(comEstagio("Kianda Tech", "EM_CURSO"));

        job.enviar();

        List<Map<String, Object>> a = avisos();
        assertThat(a).hasSize(1);
        assertThat(a.get(0).get("referencia")).isEqualTo("relatorio-semanal:" + e + ":2026-11-23");
        assertThat(a.get(0).get("email_estado")).isEqualTo("PENDENTE");
        assertThat(a.get(0).get("titulo")).isEqualTo("Relatório semanal");
        assertThat((String) a.get(0).get("mensagem")).startsWith("O relatório de 23 a 29 nov. 2026 segue por email para ");
        assertThat(a.get(0).get("link")).isEqualTo("/empresa/relatorios");
        assertThat(((Number) a.get(0).get("destinatario_id")).longValue()).isEqualTo(d.responsavel(e));
    }

    @Test
    void naoEnviaSemProcessos() {
        long est = comEstagio("Parada", "CONCLUIDO");
        d.evento(est, "CONCLUIDO", "2026-10-15T10:00:00Z");

        job.enviar();

        assertThat(avisos()).isEmpty();
    }

    @Test
    void cadaSituacaoConta() {
        comEstagio("Em preparação", "EM_PREPARACAO");
        long concluido = comEstagio("Concluído", "CONCLUIDO");
        d.evento(concluido, "CONCLUIDO", "2026-11-25T10:00:00Z");
        d.vaga(d.empresa("Vaga aberta"), "Vaga aberta", "2026-11-01T08:00:00Z", 2);
        long comCandidatura = d.empresa("Candidatura");
        long v = d.vaga(comCandidatura, "Vaga", "2026-11-01T08:00:00Z", 1);
        jdbc.update("update vaga set estado = 'ENCERRADA' where id = ?", v);
        d.candidatura(d.estudante(inst, curso, "Candidato"), v, "2026-11-20T08:00:00Z", "SUBMETIDA");

        job.enviar();

        assertThat(avisos()).hasSize(4);
    }

    @Test
    void ignoraEmpresasInativas() {
        jdbc.update("update empresa set estado_aprovacao = 'PENDENTE' where id = ?", empresaDe(comEstagio("Por aprovar", "EM_CURSO")));
        jdbc.update("update empresa set conta_ativa = false where id = ?", empresaDe(comEstagio("Desativada", "EM_CURSO")));
        jdbc.update("update empresa set relatorio_semanal = false where id = ?", empresaDe(comEstagio("Desligou", "EM_CURSO")));
        long semResponsavel = empresaDe(comEstagio("Responsável inativo", "EM_CURSO"));
        jdbc.update("update usuario set conta_ativa = false where id = ?", d.responsavel(semResponsavel));

        job.enviar();

        assertThat(avisos()).isEmpty();
    }

    @Test
    void naoRepeteNaMesmaSemana() {
        comEstagio("Kianda Tech", "EM_CURSO");

        job.enviar();
        job.enviar();

        assertThat(avisos()).hasSize(1);
    }

    @Test
    void emailDesligado() {
        comEstagio("Kianda Tech", "EM_CURSO");
        when(envio.ligado()).thenReturn(false);

        job.enviar();

        assertThat(avisos()).isEmpty();
    }

    @Test
    void umaFalhaNaoTravaAsOutras() {
        long primeira = empresaDe(comEstagio("Primeira", "EM_CURSO"));
        long segunda = empresaDe(comEstagio("Segunda", "EM_CURSO"));
        long responsavel = d.responsavel(primeira);
        doThrow(new IllegalStateException("Base indisponível"))
                .when(notificacoes).notificar(argThat(l -> l != null && !l.isEmpty() && l.get(0).destinatarioId() == responsavel), any());

        job.enviar();

        assertThat(avisos()).hasSize(1);
        assertThat(((Number) avisos().get(0).get("destinatario_id")).longValue()).isEqualTo(d.responsavel(segunda));
        assertThat(jdbc.queryForObject("select count(*) from falha_sistema where tipo = 'RELATORIO_SEMANAL' and chave = ?",
                Integer.class, "empresa:" + primeira)).isEqualTo(1);
    }
}
