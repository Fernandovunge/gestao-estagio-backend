package com.insutec.gestao_estagios.estagios;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.apoio.RelogioAjustavel;
import com.insutec.gestao_estagios.cursos.dto.PlanoCursoRequest;
import com.insutec.gestao_estagios.cursos.dto.PlanoCursoRequest.AtividadeItem;
import com.insutec.gestao_estagios.cursos.dto.PlanoCursoRequest.Modulo;
import com.insutec.gestao_estagios.cursos.service.PlanoCursoService;
import com.insutec.gestao_estagios.estagios.dto.DiaEspecialRequest;
import com.insutec.gestao_estagios.estagios.dto.HorarioEstagio;
import com.insutec.gestao_estagios.estagios.dto.HorarioRequest;
import com.insutec.gestao_estagios.estagios.dto.LocalRequest;
import com.insutec.gestao_estagios.estagios.dto.NovoInternoRequest;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Modalidade;
import com.insutec.gestao_estagios.estagios.entity.TipoDiaEspecial;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.estagios.service.ConsultaEstagioService;
import com.insutec.gestao_estagios.estagios.service.DiaEspecialService;
import com.insutec.gestao_estagios.estagios.service.EstagioInternoService;
import com.insutec.gestao_estagios.estagios.service.EstagioService;
import com.insutec.gestao_estagios.estagios.service.RecalculoPrazos;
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
import org.springframework.security.core.Authentication;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import com.insutec.gestao_estagios.estagios.dto.AcompanhamentoRequest;
import com.insutec.gestao_estagios.estagios.dto.DataFimRequest;
import com.insutec.gestao_estagios.estagios.entity.EstadoRegisto;
import com.insutec.gestao_estagios.estagios.repository.AtividadeRepository;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import static java.time.DayOfWeek.*;
import static org.assertj.core.api.Assertions.assertThat;

/** Recálculo dos prazos calculados de um estágio interno (spec 2026-11-23, secções 2 e 3). */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
@Transactional
class RecalculoPrazosIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_recalculo_prazos";
    static final RelogioAjustavel RELOGIO = new RelogioAjustavel("2027-01-20T10:00:00Z");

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

    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager em;
    @Autowired private PlanoCursoService planos;
    @Autowired private EstagioInternoService internos;
    @Autowired private EstagioService estagioService;
    @Autowired private DiaEspecialService dias;
    @Autowired private RecalculoPrazos recalculo;
    @Autowired private EstagioRepository estagios;
    @Autowired private ConsultaEstagioService consulta;
    @Autowired private RegistoDiarioRepository registos;
    @Autowired private AtividadeRepository atividadesRepo;

    private DadosPlano dados;
    private long estagio;

    @BeforeEach
    void preparar() {
        RELOGIO.acertar("2027-01-20T10:00:00Z");
        dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        long inst = jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
        Authentication coordenacao = autenticacao(dados.usuario("Coordenação", inst), "INSTITUICAO");
        long curso = jdbc.queryForObject("insert into curso (instituicao_id, nome) values (?, ?) returning id", Long.class,
                inst, "EISI " + System.nanoTime());
        planos.gravar(curso, new PlanoCursoRequest(List.of(
                new Modulo("Introdução", null, BigDecimal.valueOf(4), List.of(new AtividadeItem("Conhecer a equipa", null))),
                new Modulo("Suporte técnico", null, BigDecimal.valueOf(16), List.of(new AtividadeItem("Inventário", null),
                        new AtividadeItem("Help desk", null))))), coordenacao);
        long estudante = dados.usuario("Carla Interna", inst);
        jdbc.update("insert into estudante (usuario_id, numero_estudante, instituicao_id, curso_id) values (?, ?, ?, ?)",
                estudante, "I" + estudante, inst, curso);
        var h = new HorarioEstagio(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 18), List.of(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY),
                LocalTime.of(8, 0), LocalTime.of(15, 0), 60, Modalidade.PRESENCIAL, List.of(), new LocalRequest(-8.8383, 13.2344, 200));
        estagio = internos.criar(new NovoInternoRequest(estudante, dados.orientador, "Departamento de Informática", h), coordenacao).id();
        em.flush();
    }

    /** Prazos por título. */
    private String prazo(String titulo) {
        em.flush();
        return jdbc.queryForObject("select prazo from atividade where estagio_id = ? and titulo = ?", java.sql.Date.class,
                estagio, titulo).toString();
    }

    private void comecar(String dia) {
        jdbc.update("update estagio set estado = 'EM_CURSO', inicio_efetivo = cast(? as date) where id = ?", dia, estagio);
        em.clear();
    }

    @Test
    void mudarHorarioEmPreparacaoRecalcula() {
        assertThat(prazo("Help desk")).isEqualTo("2027-02-04");
        // De 6 h para 4 h por dia: as 20 h só se completam no 5.º dia.
        estagioService.alterarHorario(estagio, new HorarioRequest(LocalTime.of(8, 0), LocalTime.of(12, 0), 60), dados.comoOrientador());
        assertThat(prazo("Help desk")).isEqualTo("2027-02-05");
        assertThat(prazo("Conhecer a equipa")).isEqualTo("2027-02-01");
    }

    @Test
    void naoMexeEmPrazosManuais() {
        jdbc.update("update atividade set prazo = date '2027-02-10', prazo_calculado = false where estagio_id = ? and titulo = 'Inventário'", estagio);
        em.clear();
        estagioService.alterarHorario(estagio, new HorarioRequest(LocalTime.of(8, 0), LocalTime.of(12, 0), 60), dados.comoOrientador());
        assertThat(prazo("Inventário")).isEqualTo("2027-02-10");
        assertThat(prazo("Help desk")).isEqualTo("2027-02-05");
    }

    @Test
    void naoMexeEmEntreguesNemPassados() {
        jdbc.update("update atividade set estado = 'SUBMETIDA' where estagio_id = ? and titulo = 'Inventário'", estagio);
        comecar("2027-02-01");
        RELOGIO.acertar("2027-02-02T10:00:00Z");
        // Em curso, o prazo de 1/2 já passou: fica como estava, mesmo com um feriado no meio.
        dias.marcar(estagio, new DiaEspecialRequest(LocalDate.of(2027, 2, 3), TipoDiaEspecial.FERIADO_DISPENSA, null), dados.comoOrientador());
        assertThat(prazo("Conhecer a equipa")).isEqualTo("2027-02-01");
        assertThat(prazo("Inventário")).isEqualTo("2027-02-04");
        assertThat(prazo("Help desk")).isEqualTo("2027-02-05");
    }

    @Test
    void feriadoRecalcula() {
        comecar("2027-02-01");
        var d = dias.marcar(estagio, new DiaEspecialRequest(LocalDate.of(2027, 2, 3), TipoDiaEspecial.FERIADO_DISPENSA, null),
                dados.comoOrientador());
        assertThat(prazo("Help desk")).isEqualTo("2027-02-05");
        dias.apagar(d.id(), dados.comoOrientador());
        assertThat(prazo("Help desk")).isEqualTo("2027-02-04");
    }

    @Test
    void emCursoNaoReescreveOPassado() {
        comecar("2027-02-01");
        RELOGIO.acertar("2027-02-03T10:00:00Z");
        // Até 3/2 contam 3 dias × 6 h = 18 h; faltam 2 h do módulo 2, a 4 h por dia: 4/2 (e não 5/2).
        estagioService.alterarHorario(estagio, new HorarioRequest(LocalTime.of(8, 0), LocalTime.of(12, 0), 60), dados.comoOrientador());
        assertThat(prazo("Help desk")).isEqualTo("2027-02-04");
    }

    @Test
    void feriadoDepoisDeMudarOHorarioNaoEsqueceOHorarioAnterior() {
        comecar("2027-02-01");
        RELOGIO.acertar("2027-02-03T10:00:00Z");
        // Até 3/2: 3 dias × 6 h = 18 h; depois 4 h por dia: o módulo 2 (até 20 h) acaba a 4/2.
        estagioService.alterarHorario(estagio, new HorarioRequest(LocalTime.of(8, 0), LocalTime.of(12, 0), 60), dados.comoOrientador());
        assertThat(prazo("Help desk")).isEqualTo("2027-02-04");
        RELOGIO.acertar("2027-02-04T10:00:00Z");
        // Um feriado mais tarde não pode recontar desde o início com 4 h por dia (daria 5/2).
        dias.marcar(estagio, new DiaEspecialRequest(LocalDate.of(2027, 2, 8), TipoDiaEspecial.FERIADO_DISPENSA, null), dados.comoOrientador());
        assertThat(prazo("Help desk")).isEqualTo("2027-02-04");
    }

    @Test
    void arranqueTardioRecalculaDesdeInicioEfetivo() {
        RELOGIO.acertar("2027-02-03T10:00:00Z");
        Estagio e = estagios.findById(estagio).orElseThrow();
        e.setEstado(EstadoEstagio.EM_CURSO);
        e.setInicioEfetivo(LocalDate.of(2027, 2, 3));
        recalculo.recalcularNoArranque(e);
        assertThat(prazo("Conhecer a equipa")).isEqualTo("2027-02-03");
        assertThat(prazo("Help desk")).isEqualTo("2027-02-08");
    }

    @Test
    void orientadorDoInternoMudaDataFimEHorario() {
        comecar("2027-02-01");
        RELOGIO.acertar("2027-02-02T10:00:00Z");
        var r = estagioService.mudarDataFim(estagio, new DataFimRequest(LocalDate.of(2027, 2, 26)),
                dados.comoOrientador());
        assertThat(r.dataFim()).isEqualTo(LocalDate.of(2027, 2, 26));
        var h = estagioService.alterarHorario(estagio, new HorarioRequest(LocalTime.of(8, 0), LocalTime.of(14, 0), 60), dados.comoOrientador());
        assertThat(h.horaSaida()).isEqualTo(LocalTime.of(14, 0));
    }

    @Test
    void orientadorDoInternoNaoDefineAcompanhamento() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> estagioService.definirAcompanhamento(estagio,
                        new AcompanhamentoRequest(List.of(MONDAY), LocalTime.of(17, 0), LocalTime.of(18, 0)),
                        dados.comoOrientador()))
                .isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("Estágio não encontrado.");
    }

    @Test
    void filaPorValidarDoProfessorTemOInterno() {
        comecar("2027-02-01");
        jdbc.update("insert into registo_diario (estagio_id, data, estado, no_prazo, submetido_em) values (?, date '2027-02-01', 'SUBMETIDO', true, now())",
                estagio);
        jdbc.update("update atividade set estado = 'SUBMETIDA' where estagio_id = ? and titulo = 'Inventário'", estagio);
        em.clear();
        assertThat(registos.porValidarDoOrientador(EstadoRegisto.SUBMETIDO, dados.orientador))
                .extracting(r -> r.getEstagio().getId()).contains(estagio);
        assertThat(atividadesRepo.submetidasDoOrientador(dados.orientador)).extracting(a -> a.getEstagio().getId()).contains(estagio);
    }

    @Test
    void semPendenciasDaEmpresa() {
        assertThat(consulta.paraResponse(estagios.findById(estagio).orElseThrow(), dados.comoOrientador()).pendencias()).isEmpty();
    }

    @Test
    void fimDoPlanoNaResposta() {
        assertThat(consulta.paraResponse(estagios.findById(estagio).orElseThrow(), dados.comoOrientador()).fimDoPlano())
                .isEqualTo(LocalDate.of(2027, 2, 4));
    }
}
