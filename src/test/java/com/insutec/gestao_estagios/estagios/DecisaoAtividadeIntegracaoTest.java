package com.insutec.gestao_estagios.estagios;

import com.insutec.gestao_estagios.estagios.dto.PedirCorrecoesRequest;
import com.insutec.gestao_estagios.estagios.eventos.AtividadeCorrecaoPedida;
import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.apoio.RelogioAjustavel;
import com.insutec.gestao_estagios.estagios.dto.AtividadeDetalheResponse;
import com.insutec.gestao_estagios.estagios.dto.AtividadePorValidarResponse;
import com.insutec.gestao_estagios.estagios.dto.DecisaoAtividadeRequest;
import com.insutec.gestao_estagios.estagios.dto.NovoPrazoRequest;
import com.insutec.gestao_estagios.estagios.entity.DecisaoAtividade;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;
import com.insutec.gestao_estagios.estagios.eventos.AtividadeDecidida;
import com.insutec.gestao_estagios.estagios.eventos.AtividadeNovoPrazo;
import com.insutec.gestao_estagios.estagios.service.DecisaoAtividadeService;
import com.insutec.gestao_estagios.estagios.service.SubmissaoAtividadeService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Validar, rejeitar e dar novo prazo; fila "Atividades por validar" (spec 2026-11-15). */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
@Transactional
@RecordApplicationEvents
class DecisaoAtividadeIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_plano_decisao";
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

    @Autowired private DecisaoAtividadeService decisoes;
    @Autowired private SubmissaoAtividadeService submissoes;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager em;
    @Autowired private ApplicationEvents eventos;

    private static final String DESCRICAO = "Fiz o formulário com validação e a ligação à API.";
    private DadosPlano dados;

    @BeforeEach
    void preparar() {
        RELOGIO.acertar("2027-02-10T10:00:00Z");
        dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
    }

    private long submetida(long estagio, org.springframework.security.core.Authentication estudante) {
        long id = dados.atividade(estagio, "Ecrã de login", "2027-02-13", "POR_SUBMETER");
        submissoes.submeter(id, DESCRICAO, List.of(), estudante);
        return id;
    }

    @Test
    void validarComESemComentario() {
        long a = submetida(dados.estagio, dados.comoEstudante());
        long b = submetida(dados.estagio, dados.comoEstudante());

        AtividadeDetalheResponse r = decisoes.validar(a, new DecisaoAtividadeRequest("Bom trabalho."), dados.comoSupervisor());
        decisoes.validar(b, new DecisaoAtividadeRequest(null), dados.comoSupervisor());

        assertThat(r.atividade().estado()).isEqualTo(EstadoAtividade.VALIDADA);
        assertThat(r.submissoes().getFirst().decisao()).isEqualTo(DecisaoAtividade.VALIDADA);
        assertThat(r.submissoes().getFirst().comentario()).isEqualTo("Bom trabalho.");
        assertThat(r.submissoes().getFirst().decididaPor().id()).isEqualTo(dados.supervisor);
        assertThat(eventos.stream(AtividadeDecidida.class)).hasSize(2);
    }

    @Test
    void rejeitarExigeComentario() {
        long a = submetida(dados.estagio, dados.comoEstudante());

        assertThatThrownBy(() -> decisoes.rejeitar(a, new DecisaoAtividadeRequest("  "), dados.comoSupervisor()))
                .isInstanceOfSatisfying(ResponseStatusException.class, ex -> {
                    assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getReason()).isEqualTo("Indique o motivo da rejeição.");
                });

        var r = decisoes.rejeitar(a, new DecisaoAtividadeRequest("Falta a ligação à API."), dados.comoSupervisor());
        assertThat(r.atividade().estado()).isEqualTo(EstadoAtividade.REJEITADA);
        assertThat(r.atividade().comentario()).isEqualTo("Falta a ligação à API.");
    }

    @Test
    void soDecideSubmetidas() {
        long a = dados.atividade(dados.estagio, "A", "2027-02-20", "POR_SUBMETER");

        assertThatThrownBy(() -> decisoes.validar(a, new DecisaoAtividadeRequest(null), dados.comoSupervisor()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Só é possível decidir atividades submetidas.");
    }

    @Test
    void supervisorAnteriorNaoDecide() {
        long a = submetida(dados.estagio, dados.comoEstudante());
        long novo = dados.usuario("Novo supervisor", null);
        jdbc.update("insert into supervisor (usuario_id, empresa_id) values (?, ?)", novo, dados.empresaId);
        jdbc.update("update estagio set supervisor_id = ? where id = ?", novo, dados.estagio);
        em.clear();

        assertThatThrownBy(() -> decisoes.validar(a, new DecisaoAtividadeRequest(null), dados.comoSupervisor()))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Atividade não encontrada.");
    }

    @Test
    void estagioInterrompidoNaoDecide() {
        long a = submetida(dados.estagio, dados.comoEstudante());
        jdbc.update("update estagio set estado = 'INTERROMPIDO' where id = ?", dados.estagio);
        em.clear();

        assertThatThrownBy(() -> decisoes.validar(a, new DecisaoAtividadeRequest(null), dados.comoSupervisor()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O estágio foi interrompido.");
    }

    @Test
    void novoPrazoNumaRejeitadaPermiteSegundaEntrega() {
        long a = submetida(dados.estagio, dados.comoEstudante());
        decisoes.rejeitar(a, new DecisaoAtividadeRequest("Falta a ligação à API."), dados.comoSupervisor());

        var r = decisoes.novoPrazo(a, new NovoPrazoRequest(LocalDate.parse("2027-02-17"), "Mais uma oportunidade."),
                dados.comoSupervisor());
        assertThat(r.atividade().estado()).isEqualTo(EstadoAtividade.POR_SUBMETER);
        assertThat(r.atividade().prazo()).isEqualTo(LocalDate.parse("2027-02-17"));
        assertThat(eventos.stream(AtividadeNovoPrazo.class)).hasSize(1);

        var depois = submissoes.submeter(a, DESCRICAO + " Agora com a API.", List.of(), dados.comoEstudante());
        assertThat(depois.submissoes()).extracting(s -> s.numero()).containsExactly(1, 2);
        assertThat(depois.submissoes().getFirst().decisao()).isEqualTo(DecisaoAtividade.REJEITADA);
        assertThat(depois.historico()).extracting(h -> h.evento()).contains("REJEITADA", "NOVO_PRAZO");
    }

    @Test
    void novoPrazoSoEmNaoEntreguesOuRejeitadasEComDataFutura() {
        long porSubmeter = dados.atividade(dados.estagio, "A", "2027-02-20", "POR_SUBMETER");
        long naoEntregue = dados.atividade(dados.estagio, "B", "2027-02-05", "NAO_ENTREGUE");

        assertThatThrownBy(() -> decisoes.novoPrazo(porSubmeter,
                new NovoPrazoRequest(LocalDate.parse("2027-02-25"), "Motivo válido."), dados.comoSupervisor()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Só é possível dar novo prazo a atividades não entregues ou rejeitadas.");
        assertThatThrownBy(() -> decisoes.novoPrazo(naoEntregue,
                new NovoPrazoRequest(LocalDate.parse("2027-02-09"), "Motivo válido."), dados.comoSupervisor()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O prazo deve ser hoje ou depois.");
        assertThat(decisoes.novoPrazo(naoEntregue, new NovoPrazoRequest(LocalDate.parse("2027-02-10"), "Doença."),
                dados.comoSupervisor()).atividade().estado()).isEqualTo(EstadoAtividade.POR_SUBMETER);
    }

    @Test
    void filaDoSupervisorEDoOrientador() {
        long normal = submetida(dados.estagio, dados.comoEstudante());
        RELOGIO.acertar("2027-02-10T09:00:00Z");
        long externa = submetida(dados.externo, dados.comoEstudanteExterno());
        dados.atividade(dados.estagio, "Por submeter", "2027-02-20", "POR_SUBMETER");

        List<AtividadePorValidarResponse> sup = decisoes.porValidar(dados.comoSupervisor());
        List<AtividadePorValidarResponse> ori = decisoes.porValidar(dados.comoOrientador());

        assertThat(sup).extracting(AtividadePorValidarResponse::atividadeId).containsExactly(normal);
        assertThat(sup.getFirst().estudante().nome()).isEqualTo("Ana Silva");
        assertThat(ori).extracting(AtividadePorValidarResponse::atividadeId).containsExactly(externa);
    }

    @Test
    void orientadorDecideNoExterno() {
        long a = submetida(dados.externo, dados.comoEstudanteExterno());

        assertThat(decisoes.validar(a, new DecisaoAtividadeRequest(null), dados.comoOrientador()).atividade().estado())
                .isEqualTo(EstadoAtividade.VALIDADA);
        long b = submetida(dados.estagio, dados.comoEstudante());
        assertThatThrownBy(() -> decisoes.validar(b, new DecisaoAtividadeRequest(null), dados.comoOrientador()))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    // ---------- Pedir correções e nova versão (spec 2026-11-16 §6) ----------

    @Test
    void pedirCorrecoesComObservacoesEPrazo() {
        long a = submetida(dados.estagio, dados.comoEstudante());

        AtividadeDetalheResponse r = decisoes.pedirCorrecoes(a,
                new PedirCorrecoesRequest("Documente o PUT e o erro 404.", LocalDate.parse("2027-02-20")), dados.comoSupervisor());

        assertThat(r.atividade().estado()).isEqualTo(EstadoAtividade.EM_CORRECAO);
        assertThat(r.atividade().prazo()).isEqualTo(LocalDate.parse("2027-02-20"));
        assertThat(r.submissoes().getFirst().decisao()).isEqualTo(DecisaoAtividade.CORRECAO);
        assertThat(r.submissoes().getFirst().comentario()).isEqualTo("Documente o PUT e o erro 404.");
        assertThat(r.historico()).extracting(h -> h.evento()).contains("CORRECAO_PEDIDA");
        assertThat(eventos.stream(AtividadeCorrecaoPedida.class)).hasSize(1);
    }

    @Test
    void pedirCorrecoesSemObservacoes422ESemPrazoUsaOAtual() {
        long a = submetida(dados.estagio, dados.comoEstudante());

        assertThatThrownBy(() -> decisoes.pedirCorrecoes(a, new PedirCorrecoesRequest(" ", null), dados.comoSupervisor()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Indique as observações da correção.");
        assertThatThrownBy(() -> decisoes.pedirCorrecoes(a,
                new PedirCorrecoesRequest("Falta a documentação.", LocalDate.parse("2027-02-09")), dados.comoSupervisor()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O prazo da correção deve ser hoje ou depois.");

        AtividadeDetalheResponse r = decisoes.pedirCorrecoes(a, new PedirCorrecoesRequest("Falta a documentação.", null),
                dados.comoSupervisor());
        assertThat(r.atividade().prazo()).isEqualTo(LocalDate.parse("2027-02-13"));
    }

    @Test
    void semPrazoNumaAtividadeJaForaDoPrazoPedeUm() {
        long a = submetida(dados.estagio, dados.comoEstudante());
        RELOGIO.acertar("2027-02-15T10:00:00Z");

        assertThatThrownBy(() -> decisoes.pedirCorrecoes(a, new PedirCorrecoesRequest("Falta a documentação.", null),
                dados.comoSupervisor())).hasMessage("Indique o prazo da correção.");
    }

    @Test
    void novaVersaoDepoisDeCorrecaoMantemAAnterior() {
        long a = submetida(dados.estagio, dados.comoEstudante());
        decisoes.pedirCorrecoes(a, new PedirCorrecoesRequest("Documente o PUT.", null), dados.comoSupervisor());

        AtividadeDetalheResponse r = submissoes.submeter(a, "Documentei o PUT e acrescentei os exemplos de erro.", List.of(),
                dados.comoEstudante());

        assertThat(r.atividade().estado()).isEqualTo(EstadoAtividade.SUBMETIDA);
        assertThat(r.submissoes()).hasSize(2);
        assertThat(r.submissoes().get(0).descricao()).isEqualTo(DESCRICAO);
        assertThat(r.submissoes().get(0).decisao()).isEqualTo(DecisaoAtividade.CORRECAO);
        assertThat(r.submissoes().get(1).numero()).isEqualTo(2);
        assertThat(r.historico()).extracting(h -> h.evento()).contains("NOVA_VERSAO");
    }

    @Test
    void novaVersaoForaDeCorrecao422() {
        long a = submetida(dados.estagio, dados.comoEstudante());

        assertThatThrownBy(() -> submissoes.submeter(a, "Outra versão da mesma entrega, sem pedido.", List.of(),
                dados.comoEstudante()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Esta atividade não está à espera de entrega.");
        assertThat(jdbc.queryForObject("select count(*) from atividade_submissao where atividade_id = ?", Long.class, a))
                .isEqualTo(1);
    }

    @Test
    void entregaEmExecucao() {
        long a = dados.atividade(dados.estagio, "Relatório", "2027-02-13", "EM_EXECUCAO");

        assertThat(submissoes.submeter(a, DESCRICAO, List.of(), dados.comoEstudante()).atividade().estado())
                .isEqualTo(EstadoAtividade.SUBMETIDA);
    }

    @Test
    void validarPreencheConcluidaEm() {
        long a = submetida(dados.estagio, dados.comoEstudante());

        AtividadeDetalheResponse r = decisoes.validar(a, new DecisaoAtividadeRequest(null), dados.comoSupervisor());

        assertThat(r.atividade().concluidaEm()).isEqualTo(java.time.Instant.parse("2027-02-10T10:00:00Z"));
    }

    @Test
    void novoPrazoVoltaAEmExecucaoSeComecada() {
        long a = submetida(dados.estagio, dados.comoEstudante());
        jdbc.update("update atividade set iniciada_em = now() where id = ?", a);
        em.clear();
        decisoes.rejeitar(a, new DecisaoAtividadeRequest("Não corresponde ao plano."), dados.comoSupervisor());

        AtividadeDetalheResponse r = decisoes.novoPrazo(a, new NovoPrazoRequest(LocalDate.parse("2027-02-25"), "Nova oportunidade."),
                dados.comoSupervisor());

        assertThat(r.atividade().estado()).isEqualTo(EstadoAtividade.EM_EXECUCAO);
    }
}
