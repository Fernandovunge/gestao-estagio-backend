package com.insutec.gestao_estagios.estagios;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.apoio.RelogioAjustavel;
import com.insutec.gestao_estagios.estagios.eventos.AtividadeNaoEntregue;
import com.insutec.gestao_estagios.estagios.eventos.AtividadePrazoProximo;
import com.insutec.gestao_estagios.estagios.service.PrazosAtividades;
import jakarta.persistence.EntityManager;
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
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/** A tarefa de hora a hora fecha os prazos falhados e lembra os que estão a terminar (spec 2026-11-15). */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "app.estagios.transicoes-cron=-"})
@Transactional
@RecordApplicationEvents
class PrazosAtividadesIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_plano_prazos";
    static final RelogioAjustavel RELOGIO = new RelogioAjustavel("2027-02-10T10:00:00Z");

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @TestConfiguration
    static class Relogio {
        @Bean
        @Primary
        RelogioAjustavel relogioDoTeste() {
            return RELOGIO;
        }
    }

    @Autowired private PrazosAtividades prazos;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager em;
    @Autowired private ApplicationEvents eventos;

    private DadosPlano dados;

    @BeforeEach
    void preparar() {
        RELOGIO.acertar("2027-02-10T10:00:00Z");   // hoje = 10/02 em Luanda
        dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
    }

    private String estado(long id) {
        em.flush();
        return jdbc.queryForObject("select estado from atividade where id = ?", String.class, id);
    }

    @Test
    void prazoDeOntemFicaNaoEntregueEODeHojeNao() {
        long ontem = dados.atividade(dados.estagio, "Ontem", "2027-02-09", "POR_SUBMETER");
        long hoje = dados.atividade(dados.estagio, "Hoje", "2027-02-10", "POR_SUBMETER");

        PrazosAtividades.Resultado r = prazos.processar();

        assertThat(estado(ontem)).isEqualTo("NAO_ENTREGUE");
        assertThat(estado(hoje)).isEqualTo("POR_SUBMETER");
        assertThat(r.naoEntregues()).isEqualTo(1);
        assertThat(eventos.stream(AtividadeNaoEntregue.class)).hasSize(1);
        assertThat(jdbc.queryForObject("select count(*) from atividade_historico where atividade_id = ? and evento = 'NAO_ENTREGUE'",
                Long.class, ontem)).isEqualTo(1);
    }

    @Test
    void concluidoTambemFechaMasPreparacaoEInterrompidoNao() {
        jdbc.update("update estagio set estado = 'CONCLUIDO' where id = ?", dados.estagio);
        jdbc.update("update estagio set estado = 'INTERROMPIDO' where id = ?", dados.externo);
        long concluido = dados.atividade(dados.estagio, "A", "2027-02-09", "POR_SUBMETER");
        long interrompido = dados.atividade(dados.externo, "B", "2027-02-09", "POR_SUBMETER");
        DadosPlano prep = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-02-01", "2027-03-31");
        long preparacao = prep.atividade(prep.estagio, "C", "2027-02-09", "POR_SUBMETER");

        prazos.processar();

        assertThat(estado(concluido)).isEqualTo("NAO_ENTREGUE");
        assertThat(estado(interrompido)).isEqualTo("POR_SUBMETER");
        assertThat(estado(preparacao)).isEqualTo("POR_SUBMETER");
    }

    @Test
    void lembreteADoisDiasUmaSoVez() {
        long doisDias = dados.atividade(dados.estagio, "Perto", "2027-02-12", "POR_SUBMETER");
        long tresDias = dados.atividade(dados.estagio, "Longe", "2027-02-13", "POR_SUBMETER");

        assertThat(prazos.processar().lembretes()).isEqualTo(1);
        assertThat(prazos.processar().lembretes()).isZero();

        assertThat(eventos.stream(AtividadePrazoProximo.class)).extracting(AtividadePrazoProximo::atividadeId)
                .containsExactly(doisDias);
        em.flush();
        assertThat(jdbc.queryForObject("select lembrete_enviado from atividade where id = ?", Boolean.class, tresDias))
                .isFalse();
    }

    @Test
    void segundaCorridaNoMesmoDiaNaoRepete() {
        dados.atividade(dados.estagio, "Ontem", "2027-02-09", "POR_SUBMETER");

        prazos.processar();
        PrazosAtividades.Resultado segunda = prazos.processar();

        assertThat(segunda.naoEntregues()).isZero();
        assertThat(eventos.stream(AtividadeNaoEntregue.class)).hasSize(1);
    }

    @Test
    void lembreteSoComEstagioEmCurso() {
        jdbc.update("update estagio set estado = 'CONCLUIDO' where id = ?", dados.estagio);
        dados.atividade(dados.estagio, "Perto", "2027-02-11", "POR_SUBMETER");

        assertThat(prazos.processar().lembretes()).isZero();
    }

    @Test
    void correcaoEExecucaoComPrazoPassadoFicamNaoEntregues() {
        long correcao = dados.atividade(dados.estagio, "Correção", "2027-02-09", "EM_CORRECAO");
        long execucao = dados.atividade(dados.estagio, "Execução", "2027-02-09", "EM_EXECUCAO");

        prazos.processar();

        assertThat(estado(correcao)).isEqualTo("NAO_ENTREGUE");
        assertThat(estado(execucao)).isEqualTo("NAO_ENTREGUE");
    }

    @Test
    void lembreteTambemEmExecucaoECorrecao() {
        long execucao = dados.atividade(dados.estagio, "Execução", "2027-02-11", "EM_EXECUCAO");
        long correcao = dados.atividade(dados.estagio, "Correção", "2027-02-12", "EM_CORRECAO");

        PrazosAtividades.Resultado r = prazos.processar();

        assertThat(r.lembretes()).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from atividade where id in (?, ?) and lembrete_enviado", Long.class,
                execucao, correcao)).isEqualTo(2);
    }
}
