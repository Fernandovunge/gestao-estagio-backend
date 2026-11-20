package com.insutec.gestao_estagios.estagios;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.estagios.dto.PlanoModeloResponse;
import com.insutec.gestao_estagios.estagios.dto.PlanoEstagioResponse;
import com.insutec.gestao_estagios.estagios.dto.PlanoEstagioRequest;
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
    @Autowired private com.insutec.gestao_estagios.estagios.service.SubmissaoAtividadeService submissoes;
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

    private static PlanoRequest justificado(PlanoRequest.Item... itens) {
        return new PlanoRequest(List.of(itens), "Ajuste combinado com o estagiário.");
    }

    /** Item com todos os campos de uma atividade existente, mudando só o que se indicar. */
    private static PlanoRequest.Item copia(AtividadeResponse a, String titulo, LocalDate inicio, LocalDate prazo, String orientacoes) {
        return new PlanoRequest.Item(a.id(), titulo, a.descricao(), prazo, a.faseId(), a.codigo(), a.objetivo(),
                a.competencias(), orientacoes, inicio, a.responsavel(), a.resultadoEsperado(), a.criterioConclusao(),
                a.evidencia());
    }

    private PlanoModeloResponse modeloCompleto(DadosPlano dados) {
        return modelos.criar(new PlanoModeloRequest("Web completo", "Engenharia", "presencial",
                "Participar numa aplicação real.", List.of("Aprender Spring"), List.of(), List.of("Java"),
                List.of(new PlanoModeloRequest.Fase("f1", "Integração", "Conhecer a equipa")),
                List.of(new PlanoModeloRequest.Item("API REST", "Endpoints", "f1", null, "Backend", List.of("Java"),
                        "Analisar, fazer, testar", 3, 10, "Supervisor", "Endpoints documentados", "Testes a passar",
                        "Código"))), dados.comoEmpresa());
    }

    @Test
    void aplicarModeloCalculaOsPrazosEDeixaForaComoPendencia() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-03-01", "2027-03-30");
        var m = modelos.criar(new PlanoModeloRequest("Web", List.of(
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
        var m = modelos.criar(new PlanoModeloRequest("Web", List.of(new PlanoModeloRequest.Item("A", null, 1))),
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

        List<AtividadeResponse> r = plano.gravar(dados.estagio, justificado(igual(sub),
                new PlanoRequest.Item(porSubmeter, "Login", "Com validação", d("2027-02-25"))), dados.comoEmpresa());

        assertThat(r).filteredOn(a -> a.id() == porSubmeter).extracting(AtividadeResponse::prazo)
                .containsExactly(d("2027-02-25"));
    }

    @Test
    void emCursoNaoMexeNumaSubmetida() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        long submetida = dados.atividade(dados.estagio, "Ambiente", "2027-02-05", "SUBMETIDA");

        assertThatThrownBy(() -> plano.gravar(dados.estagio,
                justificado(new PlanoRequest.Item(submetida, "Ambiente", null, d("2027-02-28"))), dados.comoEmpresa()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Só é possível alterar atividades ainda não entregues.");
        assertThatThrownBy(() -> plano.gravar(dados.estagio, new PlanoRequest(List.of(), "Já não é preciso."),
                dados.comoEmpresa()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Só é possível alterar atividades ainda não entregues.");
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
                .isInstanceOf(RegraNegocioException.class).hasMessage("Indique a justificação da alteração.");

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
                justificado(new PlanoRequest.Item(id, "Login", null, d("2027-02-09"))), dados.comoEmpresa()))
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
    void estudanteSoLe() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-03-01", "2027-03-30");
        plano.gravar(dados.estagio, pedido(novo("A", "2027-03-05")), dados.comoEmpresa());

        // Na preparação o plano ainda não é do estagiário: só o vê depois de formalizado (spec 2026-11-20).
        assertThat(plano.listar(dados.estagio, dados.comoEstudante())).isEmpty();
        assertThatThrownBy(() -> plano.gravar(dados.estagio, pedido(novo("B", "2027-03-05")), dados.comoEstudante()))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void estudanteSoVeOPlanoDepoisDeFormalizado() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-03-01", "2027-03-30");
        plano.gravar(dados.estagio, pedido(novo("A", "2027-03-05")), dados.comoEmpresa());
        plano.gravarPlano(dados.estagio, new com.insutec.gestao_estagios.estagios.dto.PlanoEstagioRequest(
                "Engenharia", null, "Objetivo.", List.of(), List.of(),
                List.of(new com.insutec.gestao_estagios.estagios.dto.PlanoEstagioRequest.Fase(null, "Integração", null)), null),
                dados.comoEmpresa());
        long atividade = plano.listar(dados.estagio, dados.comoEmpresa()).get(0).id();

        var cabecalho = plano.obterPlano(dados.estagio, dados.comoEstudante());
        assertThat(cabecalho.objetivoGeral()).isNull();
        assertThat(cabecalho.fases()).isEmpty();
        assertThat(cabecalho.historico()).isEmpty();
        assertThatThrownBy(() -> submissoes.obter(atividade, dados.comoEstudante()))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Atividade não encontrada.");
        assertThat(plano.obterPlano(dados.estagio, dados.comoEmpresa()).objetivoGeral()).isEqualTo("Objetivo.");
        assertThat(submissoes.obter(atividade, dados.comoSupervisor()).atividade().titulo()).isEqualTo("A");

        em.flush();
        jdbc.update("update estagio set estado = 'EM_CURSO', inicio_efetivo = data_inicio where id = ?", dados.estagio);
        em.clear();
        assertThat(plano.listar(dados.estagio, dados.comoEstudante())).hasSize(1);
        assertThat(plano.obterPlano(dados.estagio, dados.comoEstudante()).objetivoGeral()).isEqualTo("Objetivo.");
        assertThat(submissoes.obter(atividade, dados.comoEstudante()).atividade().titulo()).isEqualTo("A");
    }

    @Test
    void estagioInterrompidoNaPreparacaoNuncaMostraOPlanoAoEstudante() {
        // A coordenação pode interromper antes do início: o plano nunca foi formalizado e continua interno.
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-03-01", "2027-03-30");
        plano.gravar(dados.estagio, pedido(novo("A", "2027-03-05")), dados.comoEmpresa());
        plano.gravarPlano(dados.estagio, new com.insutec.gestao_estagios.estagios.dto.PlanoEstagioRequest(
                "Engenharia", null, "Objetivo.", List.of(), List.of(),
                List.of(new com.insutec.gestao_estagios.estagios.dto.PlanoEstagioRequest.Fase(null, "Integração", null)), null),
                dados.comoEmpresa());
        long atividade = plano.listar(dados.estagio, dados.comoEmpresa()).get(0).id();

        em.flush();
        jdbc.update("update estagio set estado = 'INTERROMPIDO', inicio_efetivo = null where id = ?", dados.estagio);
        em.clear();

        assertThat(plano.listar(dados.estagio, dados.comoEstudante())).isEmpty();
        assertThat(plano.obterPlano(dados.estagio, dados.comoEstudante()).objetivoGeral()).isNull();
        assertThatThrownBy(() -> submissoes.obter(atividade, dados.comoEstudante()))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Atividade não encontrada.");
        assertThat(plano.listar(dados.estagio, dados.comoEmpresa())).hasSize(1);

        // Interrompido depois de começar: o plano foi formalizado e o estudante continua a vê-lo.
        em.flush();
        jdbc.update("update estagio set inicio_efetivo = data_inicio where id = ?", dados.estagio);
        em.clear();
        assertThat(plano.listar(dados.estagio, dados.comoEstudante())).hasSize(1);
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

    // ---------- Plano do estágio ajustado (spec 2026-11-16 §4) ----------

    @Test
    void aplicarModeloCopiaTudo() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-03-01", "2027-03-30");
        PlanoModeloResponse m = modeloCompleto(dados);

        List<AtividadeResponse> r = plano.aplicarModelo(dados.estagio, m.id(), dados.comoEmpresa());

        PlanoEstagioResponse p = plano.obterPlano(dados.estagio, dados.comoEmpresa());
        assertThat(p.departamento()).isEqualTo("Engenharia");
        assertThat(p.objetivoGeral()).isEqualTo("Participar numa aplicação real.");
        assertThat(p.objetivosEspecificos()).containsExactly("Aprender Spring");
        assertThat(p.competencias()).containsExactly("Java");
        assertThat(p.modeloOrigemId()).isEqualTo(m.id());
        assertThat(p.fases()).singleElement().satisfies(f -> assertThat(f.nome()).isEqualTo("Integração"));
        assertThat(r).singleElement().satisfies(a -> {
            assertThat(a.faseId()).isEqualTo(p.fases().get(0).id());
            assertThat(a.codigo()).isEqualTo("A01");
            assertThat(a.dataInicioPrevista()).isEqualTo(d("2027-03-03"));
            assertThat(a.prazo()).isEqualTo(d("2027-03-10"));
            assertThat(a.criterioConclusao()).isEqualTo("Testes a passar");
            assertThat(a.competencias()).containsExactly("Java");
        });
    }

    @Test
    void planoBaseDaVagaAplicadoAoDefinirDatas() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-03-01", "2027-03-30");
        PlanoModeloResponse m = modeloCompleto(dados);
        jdbc.update("update vaga set plano_modelo_id = ? where id = (select vaga_id from estagio where id = ?)", m.id(), dados.estagio);
        jdbc.update("update estagio set data_inicio = null, data_fim = null where id = ?", dados.estagio);
        em.clear();

        plano.aplicarPlanoBaseSePossivel(estagios.findById(dados.estagio).orElseThrow(), null);

        assertThat(plano.listar(dados.estagio, dados.comoEmpresa())).isEmpty();   // ainda sem datas
        jdbc.update("update estagio set data_inicio = date '2027-03-01', data_fim = date '2027-03-30' where id = ?", dados.estagio);
        em.clear();
        plano.aplicarPlanoBaseSePossivel(estagios.findById(dados.estagio).orElseThrow(), null);

        assertThat(plano.listar(dados.estagio, dados.comoEmpresa())).extracting(AtividadeResponse::titulo).containsExactly("API REST");
        assertThat(plano.obterPlano(dados.estagio, dados.comoEmpresa()).historico())
                .extracting(PlanoEstagioResponse.Historico::evento).contains("PLANO_APLICADO");
    }

    @Test
    void segundaDefinicaoDeDatasNaoSubstituiAtividades() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-03-01", "2027-03-30");
        PlanoModeloResponse m = modeloCompleto(dados);
        jdbc.update("update vaga set plano_modelo_id = ? where id = (select vaga_id from estagio where id = ?)", m.id(), dados.estagio);
        plano.gravar(dados.estagio, pedido(novo("Feita à mão", "2027-03-05")), dados.comoEmpresa());
        em.flush();
        em.clear();

        plano.aplicarPlanoBaseSePossivel(estagios.findById(dados.estagio).orElseThrow(), null);

        assertThat(plano.listar(dados.estagio, dados.comoEmpresa())).extracting(AtividadeResponse::titulo)
                .containsExactly("Feita à mão");
    }

    @Test
    void formalizaAoComecar() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-02-01", "2027-03-30");

        plano.formalizar(estagios.findById(dados.estagio).orElseThrow());

        PlanoEstagioResponse p = plano.obterPlano(dados.estagio, dados.comoEmpresa());
        assertThat(p.formalizadoEm()).isEqualTo(Instant.parse("2027-02-10T10:00:00Z"));
        assertThat(p.historico()).extracting(PlanoEstagioResponse.Historico::evento).contains("FORMALIZADO");
    }

    @Test
    void depoisDeFormalizadoSemJustificacao422() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        long id = dados.atividade(dados.estagio, "Login", "2027-02-20", "POR_SUBMETER");

        assertThat(plano.obterPlano(dados.estagio, dados.comoEmpresa()).formalizadoEm()).isNotNull();
        assertThatThrownBy(() -> plano.gravar(dados.estagio,
                pedido(new PlanoRequest.Item(id, "Login", null, d("2027-02-25"))), dados.comoEmpresa()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Indique a justificação da alteração.");
        assertThatThrownBy(() -> plano.gravarPlano(dados.estagio, new PlanoEstagioRequest(null, null, "Novo objetivo.",
                List.of(), List.of(), List.of(), null), dados.comoEmpresa()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Indique a justificação da alteração.");
    }

    @Test
    void comJustificacaoGravaEHistorico() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        long id = dados.atividade(dados.estagio, "Login", "2027-02-20", "POR_SUBMETER");

        plano.gravar(dados.estagio, justificado(new PlanoRequest.Item(id, "Login", null, d("2027-02-25"))), dados.comoEmpresa());
        plano.gravarPlano(dados.estagio, new PlanoEstagioRequest("TI", null, "Novo objetivo.", List.of(), List.of(),
                List.of(new PlanoEstagioRequest.Fase(null, "Execução", null)), "Combinado na reunião."), dados.comoEmpresa());
        em.flush();

        assertThat(jdbc.queryForObject("select detalhe from atividade_historico where atividade_id = ? and evento = 'ALTERADA'",
                String.class, id)).isEqualTo("Ajuste combinado com o estagiário.");
        PlanoEstagioResponse p = plano.obterPlano(dados.estagio, dados.comoEmpresa());
        assertThat(p.objetivoGeral()).isEqualTo("Novo objetivo.");
        assertThat(p.fases()).extracting(PlanoEstagioResponse.Fase::nome).containsExactly("Execução");
        assertThat(p.historico()).filteredOn(h -> h.evento().equals("PLANO_ALTERADO"))
                .singleElement().satisfies(h -> assertThat(h.detalhe()).startsWith("Combinado na reunião."));
    }

    @Test
    void supervisorAjustaDatasEOrientacoes() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        dados.atividade(dados.estagio, "Login", "2027-02-20", "POR_SUBMETER");
        AtividadeResponse a = plano.listar(dados.estagio, dados.comoSupervisor()).get(0);

        List<AtividadeResponse> r = plano.gravar(dados.estagio, new PlanoRequest(List.of(
                copia(a, "Login", d("2027-02-12"), d("2027-02-27"), "Usar a API nova.")), "A API só fica pronta dia 18."),
                dados.comoSupervisor());

        assertThat(r.get(0).prazo()).isEqualTo(d("2027-02-27"));
        assertThat(r.get(0).dataInicioPrevista()).isEqualTo(d("2027-02-12"));
        assertThat(r.get(0).orientacoes()).isEqualTo("Usar a API nova.");
    }

    @Test
    void supervisorNaoCriaNemCancelaNemMudaTitulo() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        dados.atividade(dados.estagio, "Login", "2027-02-20", "POR_SUBMETER");
        AtividadeResponse a = plano.listar(dados.estagio, dados.comoSupervisor()).get(0);
        String msg = "O supervisor só ajusta datas, orientações e responsável.";

        assertThatThrownBy(() -> plano.gravar(dados.estagio, new PlanoRequest(List.of(copia(a, "Login", null, a.prazo(), null),
                novo("Nova", "2027-03-01")), "x x x x x"), dados.comoSupervisor())).hasMessage(msg);
        assertThatThrownBy(() -> plano.gravar(dados.estagio, new PlanoRequest(List.of(), "x x x x x"), dados.comoSupervisor()))
                .hasMessage(msg);
        assertThatThrownBy(() -> plano.gravar(dados.estagio, new PlanoRequest(List.of(copia(a, "Outro título", null, a.prazo(), null)),
                "x x x x x"), dados.comoSupervisor())).hasMessage(msg);
        assertThat(jdbc.queryForObject("select titulo from atividade where id = ?", String.class, a.id())).isEqualTo("Login");
    }

    @Test
    void inicioPrevistoForaDoIntervalo() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-03-01", "2027-03-30");
        PlanoRequest.Item i = new PlanoRequest.Item(null, "A", null, d("2027-03-10"), null, null, null, null, null,
                d("2027-03-12"), null, null, null, null);

        assertThatThrownBy(() -> plano.gravar(dados.estagio, pedido(i), dados.comoEmpresa()))
                .hasMessage("O início previsto tem de estar entre o início do estágio e o prazo.");
    }

    @Test
    void antesDeFormalizarTudoLivreEFasesDoEstagio() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-03-01", "2027-03-30");

        PlanoEstagioResponse p = plano.gravarPlano(dados.estagio, new PlanoEstagioRequest("TI", "presencial", "Objetivo.",
                List.of("Um"), List.of("Git"), List.of(new PlanoEstagioRequest.Fase(null, "Integração", null)), null),
                dados.comoEmpresa());
        Long fase = p.fases().get(0).id();
        List<AtividadeResponse> r = plano.gravar(dados.estagio, pedido(new PlanoRequest.Item(null, "A", null,
                d("2027-03-10"), fase, null, null, List.of("Git"), null, null, null, null, null, null)), dados.comoEmpresa());

        assertThat(p.formalizadoEm()).isNull();
        assertThat(r.get(0).faseId()).isEqualTo(fase);
        assertThat(r.get(0).codigo()).isEqualTo("A01");
    }

    // ---------- Revisão final (2026-11-16) ----------

    @Test
    void regravarCabecalhoSemMudancasNaoPedeJustificacao() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        List<String> comp = List.of("Java", "Git", "SQL", "Docker");
        plano.gravarPlano(dados.estagio, new PlanoEstagioRequest(null, null, "Objetivo.", List.of(), comp, List.of(),
                "Primeira versão."), dados.comoEmpresa());
        em.flush();
        em.clear();

        // A mesma lista, por qualquer ordem, não é uma alteração.
        plano.gravarPlano(dados.estagio, new PlanoEstagioRequest(null, null, "Objetivo.", List.of(), comp, List.of(), null),
                dados.comoEmpresa());
        em.flush();
        em.clear();
        plano.gravarPlano(dados.estagio, new PlanoEstagioRequest(null, null, "Objetivo.", List.of(),
                comp.reversed(), List.of(), null), dados.comoEmpresa());

        assertThat(plano.obterPlano(dados.estagio, dados.comoEmpresa()).historico())
                .filteredOn(h -> h.evento().equals("PLANO_ALTERADO")).hasSize(1);
    }

    @Test
    void competenciaEscritaDeOutraFormaNaoEhAlteracao() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        dados.atividade(dados.estagio, "Login", "2027-02-20", "POR_SUBMETER");
        AtividadeResponse a = plano.listar(dados.estagio, dados.comoEmpresa()).get(0);
        PlanoRequest.Item comComp = new PlanoRequest.Item(a.id(), "Login", null, a.prazo(), null, null, null,
                List.of("Gestão de projetos", "Java"), null, null, null, null, null, null);
        plano.gravar(dados.estagio, new PlanoRequest(List.of(comComp), "Competências da atividade."), dados.comoEmpresa());
        em.flush();
        em.clear();
        AtividadeResponse b = plano.listar(dados.estagio, dados.comoSupervisor()).get(0);

        // O supervisor muda só o prazo, com as competências escritas de outra forma.
        PlanoRequest.Item outraForma = new PlanoRequest.Item(b.id(), "Login", null, d("2027-02-27"), null, b.codigo(), null,
                List.of("java", "gestão  de projetos"), null, null, null, null, null, null);
        List<AtividadeResponse> r = plano.gravar(dados.estagio, new PlanoRequest(List.of(outraForma), "Mais tempo."),
                dados.comoSupervisor());

        assertThat(r.get(0).prazo()).isEqualTo(d("2027-02-27"));
        // A empresa regrava sem mudar nada: não pede justificação.
        em.flush();
        em.clear();
        AtividadeResponse c = plano.listar(dados.estagio, dados.comoEmpresa()).get(0);
        plano.gravar(dados.estagio, new PlanoRequest(List.of(new PlanoRequest.Item(c.id(), "Login", null, c.prazo(), null,
                c.codigo(), null, List.of("JAVA", "Gestão de Projetos"), null, null, null, null, null, null)), null),
                dados.comoEmpresa());
    }

    @Test
    void cabecalhoEscritoAntesDasDatasNaoEhSubstituidoPeloPlanoBase() {
        DadosPlano dados = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-03-01", "2027-03-30");
        PlanoModeloResponse m = modeloCompleto(dados);
        jdbc.update("update vaga set plano_modelo_id = ? where id = (select vaga_id from estagio where id = ?)", m.id(), dados.estagio);
        jdbc.update("update estagio set data_inicio = null, data_fim = null where id = ?", dados.estagio);
        em.clear();
        plano.gravarPlano(dados.estagio, new PlanoEstagioRequest(null, null, "O meu objetivo.", List.of(), List.of(),
                List.of(new PlanoEstagioRequest.Fase(null, "Minha fase", null)), null), dados.comoEmpresa());
        em.flush();
        jdbc.update("update estagio set data_inicio = date '2027-03-01', data_fim = date '2027-03-30' where id = ?", dados.estagio);
        em.clear();

        plano.aplicarPlanoBaseSePossivel(estagios.findById(dados.estagio).orElseThrow(), null);

        PlanoEstagioResponse p = plano.obterPlano(dados.estagio, dados.comoEmpresa());
        assertThat(p.objetivoGeral()).isEqualTo("O meu objetivo.");
        assertThat(p.fases()).extracting(PlanoEstagioResponse.Fase::nome).containsExactly("Minha fase");
    }
}
