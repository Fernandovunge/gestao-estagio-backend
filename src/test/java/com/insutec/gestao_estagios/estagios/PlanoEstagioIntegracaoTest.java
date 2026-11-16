package com.insutec.gestao_estagios.estagios;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.estagios.dto.AtividadeResponse;
import com.insutec.gestao_estagios.estagios.dto.PlanoModeloRequest;
import com.insutec.gestao_estagios.estagios.dto.PlanoRequest;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;
import com.insutec.gestao_estagios.estagios.eventos.PlanoAlterado;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.estagios.service.PlanoEstagioService;
import com.insutec.gestao_estagios.estagios.service.PlanoModeloService;
import com.insutec.gestao_estagios.estagios.service.ProntidaoPlano;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import jakarta.persistence.EntityManager;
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

/** Plano de atividades de cada estágio e a pendência "Falta o plano de atividades." (spec 2026-11-15). */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
@Transactional
@RecordApplicationEvents
class PlanoEstagioIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_plano_estagio";

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    /** Hoje = 10/02/2027 em Luanda. */
    @TestConfiguration
    static class Relogio {
        @Bean
        @Primary
        Clock relogioFixo() {
            return Clock.fixed(Instant.parse("2027-02-10T10:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Autowired private PlanoEstagioService plano;
    @Autowired private PlanoModeloService modelos;
    @Autowired private ProntidaoPlano prontidao;
    @Autowired private EstagioRepository estagios;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager em;
    @Autowired private ApplicationEvents eventos;

    private static LocalDate d(String s) {
        return LocalDate.parse(s);
    }

    private static PlanoRequest.Item novo(String titulo, String prazo) {
        return new PlanoRequest.Item(null, titulo, "Descrição de " + titulo, d(prazo));
    }

    private static PlanoRequest.Item igual(AtividadeResponse a) {
        return new PlanoRequest.Item(a.id(), a.titulo(), a.descricao(), a.prazo());
    }

    private static PlanoRequest pedido(PlanoRequest.Item... itens) {
        return new PlanoRequest(List.of(itens), null);
    }

    @Test
    void aplicarModeloCalculaOsPrazosEDeixaForaComoPendencia() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-03-01", "2027-03-30");
        var m = modelos.criar(new PlanoModeloRequest("Web", null, List.of(
                new PlanoModeloRequest.Item("Ambiente", null, 1),
                new PlanoModeloRequest.Item("Login", null, 5),
                new PlanoModeloRequest.Item("Final", null, 60))), dados.comoEmpresa());

        List<AtividadeResponse> r = plano.aplicarModelo(dados.estagio, m.id(), dados.comoEmpresa());

        assertThat(r).extracting(AtividadeResponse::prazo).containsExactly(d("2027-03-01"), d("2027-03-05"), d("2027-04-29"));
        em.flush();
        em.clear();
        assertThat(prontidao.pronto(estagios.findById(dados.estagio).orElseThrow())).isFalse();
        assertThat(r).extracting(AtividadeResponse::estado).containsOnly(EstadoAtividade.POR_SUBMETER);
        assertThat(eventos.stream(PlanoAlterado.class)).hasSize(1);
    }

    @Test
    void aplicarModeloSoNaPreparacaoEComDatas() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        var m = modelos.criar(new PlanoModeloRequest("Web", null, List.of(new PlanoModeloRequest.Item("A", null, 1))),
                dados.comoEmpresa());

        assertThatThrownBy(() -> plano.aplicarModelo(dados.estagio, m.id(), dados.comoEmpresa()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Só é possível aplicar um modelo na preparação.");

        jdbc.update("update estagio set estado = 'EM_PREPARACAO', data_inicio = null, data_fim = null where id = ?", dados.estagio);
        em.clear();
        assertThatThrownBy(() -> plano.aplicarModelo(dados.estagio, m.id(), dados.comoEmpresa()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Defina as datas de início e fim antes de aplicar um modelo.");
    }

    @Test
    void naPreparacaoCriaEditaEApaga() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-03-01", "2027-03-30");
        List<AtividadeResponse> r = plano.gravar(dados.estagio,
                pedido(novo("Ambiente", "2027-03-02"), novo("Login", "2027-03-10")), dados.comoEmpresa());

        List<AtividadeResponse> depois = plano.gravar(dados.estagio, pedido(
                new PlanoRequest.Item(r.get(1).id(), "Login e registo", "Mais", d("2027-03-12")),
                novo("Testes", "2027-03-20")), dados.comoEmpresa());

        assertThat(depois).extracting(AtividadeResponse::titulo).containsExactly("Login e registo", "Testes");
        assertThat(jdbc.queryForObject("select count(*) from atividade where estagio_id = ?", Long.class, dados.estagio))
                .isEqualTo(2);
    }

    @Test
    void prazoForaDoPeriodoDa422() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-03-01", "2027-03-30");

        assertThatThrownBy(() -> plano.gravar(dados.estagio, pedido(novo("A", "2027-04-01")), dados.comoEmpresa()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O prazo está fora do período do estágio.");
    }

    @Test
    void emCursoAlteraSoAsPorSubmeter() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        long submetida = dados.atividade(dados.estagio, "Ambiente", "2027-02-05", "SUBMETIDA");
        long porSubmeter = dados.atividade(dados.estagio, "Login", "2027-02-20", "POR_SUBMETER");
        List<AtividadeResponse> atual = plano.listar(dados.estagio, dados.comoEmpresa());
        AtividadeResponse sub = atual.stream().filter(a -> a.id() == submetida).findFirst().orElseThrow();

        List<AtividadeResponse> r = plano.gravar(dados.estagio, pedido(igual(sub),
                new PlanoRequest.Item(porSubmeter, "Login", "Com validação", d("2027-02-25"))), dados.comoEmpresa());

        assertThat(r).filteredOn(a -> a.id() == porSubmeter).extracting(AtividadeResponse::prazo)
                .containsExactly(d("2027-02-25"));
    }

    @Test
    void emCursoNaoMexeNumaSubmetida() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        long submetida = dados.atividade(dados.estagio, "Ambiente", "2027-02-05", "SUBMETIDA");

        assertThatThrownBy(() -> plano.gravar(dados.estagio,
                pedido(new PlanoRequest.Item(submetida, "Ambiente", null, d("2027-02-28"))), dados.comoEmpresa()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Só é possível alterar atividades por submeter.");
        assertThatThrownBy(() -> plano.gravar(dados.estagio, new PlanoRequest(List.of(), "Já não é preciso."),
                dados.comoEmpresa()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Só é possível alterar atividades por submeter.");
        assertThat(jdbc.queryForObject("select prazo from atividade where id = ?", LocalDate.class, submetida))
                .isEqualTo(d("2027-02-05"));
    }

    @Test
    void emCursoRetirarPedeMotivoECancela() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        long porSubmeter = dados.atividade(dados.estagio, "Login", "2027-02-20", "POR_SUBMETER");
        dados.atividade(dados.estagio, "Testes", "2027-03-01", "POR_SUBMETER");
        AtividadeResponse testes = plano.listar(dados.estagio, dados.comoEmpresa()).stream()
                .filter(a -> a.titulo().equals("Testes")).findFirst().orElseThrow();

        assertThatThrownBy(() -> plano.gravar(dados.estagio, pedido(igual(testes)), dados.comoEmpresa()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Indique o motivo para cancelar atividades.");

        plano.gravar(dados.estagio, new PlanoRequest(List.of(igual(testes)), "Mudou o projeto."), dados.comoEmpresa());
        em.flush();
        assertThat(jdbc.queryForObject("select estado || ':' || motivo_cancelamento from atividade where id = ?",
                String.class, porSubmeter)).isEqualTo("CANCELADA:Mudou o projeto.");
    }

    @Test
    void emCursoPrazoNovoTemDeSerHojeOuDepois() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        long id = dados.atividade(dados.estagio, "Login", "2027-02-20", "POR_SUBMETER");

        assertThatThrownBy(() -> plano.gravar(dados.estagio,
                pedido(new PlanoRequest.Item(id, "Login", null, d("2027-02-09"))), dados.comoEmpresa()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O prazo deve ser hoje ou depois.");
    }

    @Test
    void pendenciaComPlanoVazioEComPrazoForaDepoisDeMudarAsDatas() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-03-01", "2027-03-30");
        assertThat(prontidao.pronto(estagios.findById(dados.estagio).orElseThrow())).isFalse();

        plano.gravar(dados.estagio, pedido(novo("A", "2027-03-25")), dados.comoEmpresa());
        em.flush();
        em.clear();
        assertThat(prontidao.pronto(estagios.findById(dados.estagio).orElseThrow())).isTrue();

        jdbc.update("update estagio set data_fim = date '2027-03-20' where id = ?", dados.estagio);
        em.clear();
        assertThat(prontidao.pronto(estagios.findById(dados.estagio).orElseThrow())).isFalse();
    }

    @Test
    void orientadorSoEscreveNoExterno() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-03-01", "2027-03-30");

        assertThatThrownBy(() -> plano.gravar(dados.estagio, pedido(novo("A", "2027-03-05")), dados.comoOrientador()))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        assertThat(plano.gravar(dados.externo, pedido(novo("A", "2027-03-05")), dados.comoOrientador())).hasSize(1);
    }

    @Test
    void supervisorEEstudanteSoLeem() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-03-01", "2027-03-30");
        plano.gravar(dados.estagio, pedido(novo("A", "2027-03-05")), dados.comoEmpresa());

        assertThat(plano.listar(dados.estagio, dados.comoEstudante())).hasSize(1);
        assertThatThrownBy(() -> plano.gravar(dados.estagio, pedido(novo("B", "2027-03-05")), dados.comoSupervisor()))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void avisaUmaVezESoQuandoMuda() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-03-01", "2027-03-30");
        List<AtividadeResponse> r = plano.gravar(dados.estagio,
                pedido(novo("A", "2027-03-05"), novo("B", "2027-03-06")), dados.comoEmpresa());
        assertThat(eventos.stream(PlanoAlterado.class)).hasSize(1);

        plano.gravar(dados.estagio, pedido(igual(r.get(0)), igual(r.get(1))), dados.comoEmpresa());

        assertThat(eventos.stream(PlanoAlterado.class)).hasSize(1);
    }

    @Test
    void estagioTerminadoNaoMuda() {
        DadosPlano dados = new DadosPlano(jdbc).criar("CONCLUIDO", "2026-11-01", "2027-01-31");

        assertThatThrownBy(() -> plano.gravar(dados.estagio, pedido(novo("A", "2027-01-05")), dados.comoEmpresa()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O estágio já terminou.");
    }

    @Test
    void canceladaNaoRepeteAOrdemDeUmaAtiva() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        long login = dados.atividade(dados.estagio, "Login", "2027-02-20", "POR_SUBMETER");
        dados.atividade(dados.estagio, "Testes", "2027-02-25", "POR_SUBMETER");
        AtividadeResponse testes = plano.listar(dados.estagio, dados.comoEmpresa()).stream()
                .filter(a -> a.titulo().equals("Testes")).findFirst().orElseThrow();

        plano.gravar(dados.estagio, new PlanoRequest(List.of(igual(testes)), "Já não é preciso."), dados.comoEmpresa());
        em.flush();

        List<Integer> ordens = jdbc.queryForList("select ordem from atividade where estagio_id = ? order by ordem", Integer.class, dados.estagio);
        assertThat(ordens).doesNotHaveDuplicates();
        assertThat(jdbc.queryForObject("select ordem from atividade where id = ?", Integer.class, login)).isEqualTo(2);
    }
}
