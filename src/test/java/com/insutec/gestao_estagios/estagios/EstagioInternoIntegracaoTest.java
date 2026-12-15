package com.insutec.gestao_estagios.estagios;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.cursos.dto.PlanoCursoRequest;
import com.insutec.gestao_estagios.cursos.dto.PlanoCursoRequest.AtividadeItem;
import com.insutec.gestao_estagios.cursos.dto.PlanoCursoRequest.Modulo;
import com.insutec.gestao_estagios.cursos.service.PlanoCursoService;
import com.insutec.gestao_estagios.estagios.dto.HorarioEstagio;
import com.insutec.gestao_estagios.estagios.dto.LocalRequest;
import com.insutec.gestao_estagios.estagios.dto.NovoInternoRequest;
import com.insutec.gestao_estagios.estagios.dto.PrevisaoInternoRequest;
import com.insutec.gestao_estagios.estagios.entity.Modalidade;
import com.insutec.gestao_estagios.estagios.service.EstagioInternoService;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import com.insutec.gestao_estagios.estagios.service.PlanoEstagioService;
import static java.time.DayOfWeek.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Criar o estágio interno com o plano do curso (spec 2026-11-23, secção 2). */
@SpringBootTest
@Transactional
class EstagioInternoIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_estagio_interno";

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
        registo.add("app.bootstrap-admin.nome", () -> "");
        registo.add("app.bootstrap-admin.email", () -> "");
        registo.add("app.bootstrap-admin.senha", () -> "");
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlanoCursoService planos;
    @Autowired private EstagioInternoService servico;
    @Autowired private PlanoEstagioService planoEstagio;
    @Autowired private jakarta.persistence.EntityManager em;

    private DadosPlano dados;
    private long inst;
    private long curso;
    private long estudante;
    private Authentication coordenacao;

    private static final LocalDate INICIO = LocalDate.of(2027, 2, 1);
    private static final List<java.time.DayOfWeek> SEMANA = List.of(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY);

    @BeforeEach
    void preparar() {
        dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        inst = jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
        coordenacao = autenticacao(dados.usuario("Coordenação", inst), "INSTITUICAO");
        curso = novoCurso();
        planos.gravar(curso, new PlanoCursoRequest(List.of(
                new Modulo("Introdução e ambientação", "Conhecer o INSUTEC", BigDecimal.valueOf(4),
                        List.of(new AtividadeItem("Conhecer a equipa", null), new AtividadeItem("Regras", null),
                                new AtividadeItem("Ferramentas", null))),
                new Modulo("Suporte técnico", null, BigDecimal.valueOf(16), List.of()))), coordenacao);
        estudante = novoEstudante(curso);
    }

    private long novoCurso() {
        return jdbc.queryForObject("insert into curso (instituicao_id, nome) values (?, ?) returning id", Long.class,
                inst, "EISI " + System.nanoTime());
    }

    private long novoEstudante(long cursoId) {
        long id = dados.usuario("Carla Interna", inst);
        jdbc.update("insert into estudante (usuario_id, numero_estudante, instituicao_id, curso_id) values (?, ?, ?, ?)",
                id, "I" + id, inst, cursoId);
        return id;
    }

    private static HorarioEstagio horario(LocalDate fim) {
        return new HorarioEstagio(INICIO, fim, SEMANA, LocalTime.of(8, 0), LocalTime.of(15, 0), 60, Modalidade.PRESENCIAL,
                List.of(), new LocalRequest(-8.8383, 13.2344, 200));
    }

    private NovoInternoRequest pedido(long estudanteId, LocalDate fim) {
        return new NovoInternoRequest(estudanteId, dados.orientador, "Departamento de Informática", horario(fim));
    }

    @Test
    void previsao() {
        var p = servico.previsao(new PrevisaoInternoRequest(estudante, INICIO, SEMANA, LocalTime.of(8, 0), LocalTime.of(15, 0), 60),
                coordenacao);
        // O plano acaba a 4/2 (20 h), mas as 80 h mínimas só a 18/2.
        assertThat(p.dataFimProposta()).isEqualTo(LocalDate.of(2027, 2, 18));
        assertThat(p.horasPlano()).isEqualByComparingTo("20");
    }

    @Test
    void criaComPlanoCopiado() {
        var r = servico.criar(pedido(estudante, LocalDate.of(2027, 2, 18)), coordenacao);
        em.flush();

        Map<String, Object> e = jdbc.queryForMap("""
                select e.interno, e.externo, e.setor, e.estado, e.supervisor_id, e.horario_confirmado_em, em.estado_aprovacao
                from estagio e join empresa em on em.id = e.empresa_id where e.id = ?""", r.id());
        assertThat(e.get("interno")).isEqualTo(true);
        assertThat(e.get("externo")).isEqualTo(false);
        assertThat(e.get("setor")).isEqualTo("Departamento de Informática");
        assertThat(e.get("estado")).isEqualTo("EM_PREPARACAO");
        assertThat(e.get("supervisor_id")).isNull();
        assertThat(e.get("horario_confirmado_em")).isNotNull();
        assertThat(e.get("estado_aprovacao")).isEqualTo("INTERNA");
        assertThat(r.interno()).isTrue();
        assertThat(r.setor()).isEqualTo("Departamento de Informática");

        assertThat(jdbc.queryForList("select horas from atividade_fase where estagio_id = ? order by ordem", BigDecimal.class, r.id()))
                .usingElementComparator(BigDecimal::compareTo).containsExactly(BigDecimal.valueOf(4), BigDecimal.valueOf(16));
        var atividades = jdbc.queryForList("""
                select a.titulo, a.prazo, a.data_inicio_prevista, a.prazo_calculado, f.ordem as modulo
                from atividade a join atividade_fase f on f.id = a.fase_id where a.estagio_id = ? order by a.ordem""", r.id());
        assertThat(atividades).extracting(a -> a.get("titulo"))
                .containsExactly("Conhecer a equipa", "Regras", "Ferramentas", "Suporte técnico");
        assertThat(atividades).extracting(a -> a.get("prazo").toString())
                .containsExactly("2027-02-01", "2027-02-01", "2027-02-01", "2027-02-04");
        assertThat(atividades.get(3).get("data_inicio_prevista").toString()).isEqualTo("2027-02-01");
        assertThat(atividades).allMatch(a -> Boolean.TRUE.equals(a.get("prazo_calculado")));
    }

    @Test
    void planoDoEstagioMostraAsHorasDosModulos() {
        var r = servico.criar(pedido(estudante, LocalDate.of(2027, 2, 18)), coordenacao);
        em.flush();
        var p = planoEstagio.obterPlano(r.id(), coordenacao);
        assertThat(p.fases()).extracting(f -> f.nome()).containsExactly("Introdução e ambientação", "Suporte técnico");
        assertThat(p.fases()).extracting(f -> f.horas()).usingElementComparator((a, b) -> ((BigDecimal) a).compareTo((BigDecimal) b))
                .containsExactly(BigDecimal.valueOf(4), BigDecimal.valueOf(16));
    }

    @Test
    void retiraCandidaturasAtivas() {
        long vaga = jdbc.queryForObject("select vaga_id from estagio where id = ?", Long.class, dados.estagio);
        long cand = jdbc.queryForObject("insert into candidatura (estudante_id, vaga_id, estado) values (?, ?, 'SUBMETIDA') returning id",
                Long.class, estudante, vaga);
        servico.criar(pedido(estudante, LocalDate.of(2027, 2, 18)), coordenacao);
        em.flush();
        assertThat(jdbc.queryForObject("select estado from candidatura where id = ?", String.class, cand)).isEqualTo("RETIRADA");
    }

    @Test
    void pedidoExternoPendenteFicaRejeitado() {
        long f = jdbc.queryForObject("""
                insert into ficheiro (nome_original, tipo_conteudo, tamanho_bytes, hash_sha256, caminho_relativo, dono_usuario_id)
                values ('x.pdf', 'application/pdf', 10, 'h', 'externos/x.pdf', ?) returning id""", Long.class, estudante);
        long pedido = jdbc.queryForObject("""
                insert into pedido_estagio_externo (estudante_id, empresa_nome, empresa_nif, empresa_contacto, data_inicio, data_fim,
                  modalidade, dias_trabalho, hora_entrada, hora_saida, pausa_minutos, comprovativo_ficheiro_id, estado, criado_em)
                values (?, 'Fam', '5000123456', 'a@b.ao', '2027-02-01', '2027-04-30', 'REMOTO', 'MONDAY', '09:00', '17:00', 60, ?,
                  'PENDENTE', now()) returning id""", Long.class, estudante, f);
        servico.criar(pedido(estudante, LocalDate.of(2027, 2, 18)), coordenacao);
        em.flush();
        var p = jdbc.queryForMap("select estado, motivo_rejeicao from pedido_estagio_externo where id = ?", pedido);
        assertThat(p.get("estado")).isEqualTo("REJEITADO");
        assertThat(p.get("motivo_rejeicao")).isEqualTo("O estudante passou a ter um estágio interno.");
    }

    @Test
    void jaTemEstagio() {
        assertThatThrownBy(() -> servico.criar(pedido(dados.estudante, LocalDate.of(2027, 2, 18)), coordenacao))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O estudante já tem um estágio.");
    }

    @Test
    void cursoSemPlano() {
        long semPlano = novoEstudante(novoCurso());
        assertThatThrownBy(() -> servico.criar(pedido(semPlano, LocalDate.of(2027, 2, 18)), coordenacao))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O curso deste estudante ainda não tem plano do curso.");
    }

    @Test
    void orientadorInativo() {
        jdbc.update("update usuario set conta_ativa = false where id = ?", dados.orientador);
        assertThatThrownBy(() -> servico.criar(pedido(estudante, LocalDate.of(2027, 2, 18)), coordenacao))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O orientador tem de ser um orientador ativo da instituição do estudante.");
    }

    @Test
    void dataFimAntesDoFimDoPlano() {
        planos.gravar(curso, new PlanoCursoRequest(List.of(new Modulo("Tudo", null, BigDecimal.valueOf(90), List.of()))), coordenacao);
        // 18/2 dá 84 h (passa as 80 h), mas as 90 h do plano só terminam a 19/2.
        assertThatThrownBy(() -> servico.criar(pedido(estudante, LocalDate.of(2027, 2, 18)), coordenacao))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Com este horário, as 90 h do plano só terminam a 19/02.");
    }

    @Test
    void menosDe80Horas() {
        assertThatThrownBy(() -> servico.criar(pedido(estudante, LocalDate.of(2027, 2, 17)), coordenacao))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O estágio prevê 78 horas; o mínimo é 80.");
    }
}
