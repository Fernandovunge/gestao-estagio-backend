package com.insutec.gestao_estagios.estagios;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.estagios.dto.AtividadeDetalheResponse;
import com.insutec.gestao_estagios.estagios.dto.TarefaFeitaResponse;
import com.insutec.gestao_estagios.estagios.dto.TarefaRequest;
import com.insutec.gestao_estagios.estagios.dto.TarefaResponse;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;
import com.insutec.gestao_estagios.estagios.eventos.PlanoAlterado;
import com.insutec.gestao_estagios.estagios.service.TarefaAtividadeService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.AfterAll;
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

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Tarefas como passos de uma atividade e o estado "Em execução" (spec 2026-11-16 §5 e §6). */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "app.estagios.transicoes-cron=-"})
@Transactional
@RecordApplicationEvents
class TarefasAtividadeIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_plano_tarefas";

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    /** Hoje = 10/02/2027. */
    @TestConfiguration
    static class Relogio {
        @Bean
        @Primary
        Clock relogioFixo() {
            return Clock.fixed(Instant.parse("2027-02-10T10:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Autowired private TarefaAtividadeService tarefas;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ApplicationEvents eventos;
    @Autowired private jakarta.persistence.EntityManager em;

    private static TarefaRequest t(String titulo) {
        return new TarefaRequest(titulo, null);
    }

    @Test
    void supervisorCriaTarefasEOrdena() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-03-01", "2027-03-30");
        long a = dados.atividade(dados.estagio, "API REST", "2027-03-20", "POR_SUBMETER");

        tarefas.criar(a, t("Analisar requisitos"), dados.comoSupervisor());
        AtividadeDetalheResponse d = tarefas.criar(a, t("Implementar endpoints"), dados.comoSupervisor());
        List<Long> ids = d.tarefas().stream().map(TarefaResponse::id).toList();
        AtividadeDetalheResponse r = tarefas.ordenar(a, List.of(ids.get(1), ids.get(0)), null, dados.comoSupervisor());

        assertThat(r.tarefas()).extracting(TarefaResponse::titulo).containsExactly("Implementar endpoints", "Analisar requisitos");
        assertThat(r.atividade().tarefasTotal()).isEqualTo(2);
        assertThat(eventos.stream(PlanoAlterado.class)).hasSize(3);
        assertThat(tarefas.criar(a, t("Pela empresa"), dados.comoEmpresa()).tarefas()).hasSize(3);
    }

    @Test
    void tarefaDepoisDeFormalizadoPedeJustificacao() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        long a = dados.atividade(dados.estagio, "API REST", "2027-02-20", "POR_SUBMETER");

        assertThatThrownBy(() -> tarefas.criar(a, t("Analisar"), dados.comoSupervisor()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Indique a justificação da alteração.");
        AtividadeDetalheResponse d = tarefas.criar(a, new TarefaRequest("Analisar", "Detalhe combinado."), dados.comoSupervisor());

        assertThat(d.historico()).anySatisfy(h -> {
            assertThat(h.evento()).isEqualTo("TAREFA_CRIADA");
            assertThat(h.detalhe()).contains("Detalhe combinado.");
        });
        Long id = d.tarefas().get(0).id();
        assertThatThrownBy(() -> tarefas.apagar(a, id, null, dados.comoSupervisor()))
                .hasMessage("Indique a justificação da alteração.");
        assertThat(tarefas.apagar(a, id, "Já não faz sentido.", dados.comoSupervisor()).tarefas()).isEmpty();
    }

    @Test
    void estagiarioMarcaTarefaEAtividadeFicaEmExecucao() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        long a = dados.atividade(dados.estagio, "API REST", "2027-02-20", "POR_SUBMETER");
        Long tarefa = tarefas.criar(a, new TarefaRequest("Analisar", "Detalhe."), dados.comoSupervisor()).tarefas().get(0).id();

        AtividadeDetalheResponse d = tarefas.marcar(a, tarefa, true, dados.comoEstudante());

        assertThat(d.atividade().estado()).isEqualTo(EstadoAtividade.EM_EXECUCAO);
        assertThat(d.atividade().iniciadaEm()).isEqualTo(Instant.parse("2027-02-10T10:00:00Z"));
        assertThat(d.tarefas().get(0).feita()).isTrue();
        assertThat(d.tarefas().get(0).feitaEm()).isNotNull();
        assertThat(d.historico()).extracting(h -> h.evento()).contains("INICIADA", "TAREFA_FEITA");
    }

    @Test
    void diarioMostraAsTarefasFeitasNoDia() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        long a = dados.atividade(dados.estagio, "API REST", "2027-02-20", "POR_SUBMETER");
        List<TarefaResponse> criadas = tarefas.criar(a, new TarefaRequest("Analisar", "Detalhe."), dados.comoSupervisor()).tarefas();
        tarefas.criar(a, new TarefaRequest("Por fazer", "Detalhe."), dados.comoSupervisor());
        tarefas.marcar(a, criadas.get(0).id(), true, dados.comoEstudante());
        LocalDate hoje = LocalDate.of(2027, 2, 10);

        List<TarefaFeitaResponse> l = tarefas.feitasEntre(dados.estagio, hoje.minusDays(7), hoje, dados.comoSupervisor());

        assertThat(l).singleElement().satisfies(t -> {
            assertThat(t.data()).isEqualTo(hoje);
            assertThat(t.titulo()).isEqualTo("Analisar");
            assertThat(t.atividadeTitulo()).isEqualTo("API REST");
        });
        assertThat(tarefas.feitasEntre(dados.estagio, hoje, hoje, dados.comoEstudante())).hasSize(1);
        assertThat(tarefas.feitasEntre(dados.estagio, hoje.minusDays(3), hoje.minusDays(1), dados.comoSupervisor())).isEmpty();
        assertThatThrownBy(() -> tarefas.feitasEntre(dados.estagio, hoje, hoje.minusDays(1), dados.comoSupervisor()))
                .isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> tarefas.feitasEntre(dados.estagio, hoje.minusDays(100), hoje, dados.comoSupervisor()))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void desmarcarTodasNaoVoltaAPendente() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        long a = dados.atividade(dados.estagio, "API REST", "2027-02-20", "POR_SUBMETER");
        Long tarefa = tarefas.criar(a, new TarefaRequest("Analisar", "Detalhe."), dados.comoSupervisor()).tarefas().get(0).id();
        tarefas.marcar(a, tarefa, true, dados.comoEstudante());

        AtividadeDetalheResponse d = tarefas.marcar(a, tarefa, false, dados.comoEstudante());

        assertThat(d.atividade().estado()).isEqualTo(EstadoAtividade.EM_EXECUCAO);
        assertThat(d.tarefas().get(0).feita()).isFalse();
        assertThat(d.tarefas().get(0).feitaEm()).isNull();
        assertThat(d.historico()).extracting(h -> h.evento()).contains("TAREFA_DESFEITA");
    }

    @Test
    void estudanteNaoMarcaNaPreparacao() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-03-01", "2027-03-30");
        long a = dados.atividade(dados.estagio, "API REST", "2027-03-20", "POR_SUBMETER");
        Long tarefa = tarefas.criar(a, t("Um"), dados.comoSupervisor()).tarefas().get(0).id();

        // O plano ainda é interno da empresa: para o estudante, a atividade não existe (spec 2026-11-20).
        assertThatThrownBy(() -> tarefas.marcar(a, tarefa, true, dados.comoEstudante()))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Atividade não encontrada.");
        assertThatThrownBy(() -> tarefas.comecar(a, dados.comoEstudante()))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Atividade não encontrada.");
    }

    @Test
    void comecarSemTarefas() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        long a = dados.atividade(dados.estagio, "Relatório", "2027-02-20", "POR_SUBMETER");

        AtividadeDetalheResponse d = tarefas.comecar(a, dados.comoEstudante());

        assertThat(d.atividade().estado()).isEqualTo(EstadoAtividade.EM_EXECUCAO);
        assertThat(d.atividade().tarefasTotal()).isZero();
        assertThatThrownBy(() -> tarefas.comecar(a, dados.comoEstudante()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Esta atividade já foi começada.");
    }

    @Test
    void naoMarcaTarefaDeAtividadeEntregue() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        long a = dados.atividade(dados.estagio, "API REST", "2027-02-20", "POR_SUBMETER");
        Long tarefa = tarefas.criar(a, new TarefaRequest("Analisar", "Detalhe."), dados.comoSupervisor()).tarefas().get(0).id();
        em.flush();
        jdbc.update("update atividade set estado = 'SUBMETIDA' where id = ?", a);
        em.clear();

        assertThatThrownBy(() -> tarefas.marcar(a, tarefa, true, dados.comoEstudante()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Esta atividade já foi entregue.");
        assertThatThrownBy(() -> tarefas.criar(a, new TarefaRequest("Outra", "Detalhe."), dados.comoSupervisor()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Esta atividade já foi entregue.");
    }

    @Test
    void outroEstudante404() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        long a = dados.atividade(dados.estagio, "API REST", "2027-02-20", "POR_SUBMETER");
        Long tarefa = tarefas.criar(a, new TarefaRequest("Analisar", "Detalhe."), dados.comoSupervisor()).tarefas().get(0).id();

        assertThatThrownBy(() -> tarefas.marcar(a, tarefa, true, dados.comoEstudanteExterno()))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> tarefas.criar(a, t("X y z"), dados.comoEstudante()))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void progressoNoResponse() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-03-01", "2027-03-30");
        long a = dados.atividade(dados.estagio, "API REST", "2027-03-20", "POR_SUBMETER");
        tarefas.criar(a, t("Um"), dados.comoSupervisor());
        tarefas.criar(a, t("Dois"), dados.comoSupervisor());
        AtividadeDetalheResponse d = tarefas.criar(a, t("Três"), dados.comoSupervisor());
        em.flush();
        jdbc.update("update estagio set estado = 'EM_CURSO' where id = ?", dados.estagio);
        em.clear();

        AtividadeDetalheResponse r = tarefas.marcar(a, d.tarefas().get(1).id(), true, dados.comoEstudante());

        assertThat(r.atividade().tarefasFeitas()).isEqualTo(1);
        assertThat(r.atividade().tarefasTotal()).isEqualTo(3);
    }
}
