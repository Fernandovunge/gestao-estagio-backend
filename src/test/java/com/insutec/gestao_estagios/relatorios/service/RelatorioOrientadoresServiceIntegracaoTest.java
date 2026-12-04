package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.service.RelatorioOrientadoresService.Carga;
import com.insutec.gestao_estagios.relatorios.service.RelatorioOrientadoresService.CursoOrientadores;
import com.insutec.gestao_estagios.relatorios.service.RelatorioOrientadoresService.Orientadores;
import com.insutec.gestao_estagios.relatorios.service.RelatorioOrientadoresService.PendenciaOrientador;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.math.BigDecimal;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "spring.datasource.hikari.connection-init-sql=SET TIME ZONE 'UTC'"})
class RelatorioOrientadoresServiceIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_relatorios_orientadores";
    private static final String NO_ANO = "2026-10-20T10:00:00Z";
    private static DadosCoordenacao dados;

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private RelatorioOrientadoresService orientadores;
    @Autowired private JdbcTemplate jdbc;

    private long inst, ano, curso, outroCurso, empresa;

    @BeforeEach
    void preparar() {
        if (dados == null) dados = new DadosCoordenacao(jdbc);
        inst = dados.instituicao();
        ano = dados.ano(inst, "2026-10-01", "2027-07-31");
        curso = dados.curso(inst, "Engenharia Informática");
        outroCurso = dados.curso(inst, "Gestão de Empresas");
        empresa = dados.empresa("Kianda Tech");
    }

    private Orientadores recolher(Long filtro) {
        Ambito a = DadosCoordenacao.ambito(inst, ano, "2026-10-01", "2027-07-31", null, filtro, filtro == null ? null : "Curso");
        return orientadores.recolher(a.comMes(YearMonth.of(2026, 11)));
    }

    private long estagio(long c, Long orientador, String estado) {
        long e = dados.estudante(inst, c, "Estudante " + estado);
        return dados.estagio(e, empresa, orientador, estado, "2026-11-02", "2027-02-28", NO_ANO);
    }

    private static Carga carga(Orientadores o, String nome) {
        return o.carga().stream().filter(c -> c.orientador().equals(nome)).findFirst().orElseThrow();
    }

    @Test
    void carga() {
        long luisa = dados.orientador(inst, "Luísa Neto");
        dados.departamento(luisa, "Informática");
        estagio(curso, luisa, "EM_CURSO");
        estagio(curso, luisa, "EM_CURSO");
        estagio(curso, luisa, "EM_PREPARACAO");
        estagio(curso, luisa, "CONCLUIDO");
        long manuel = dados.orientador(inst, "Manuel Sousa");
        estagio(curso, manuel, "EM_CURSO");

        Orientadores o = recolher(null);

        assertThat(o.carga()).extracting(Carga::orientador).containsExactly("Luísa Neto", "Manuel Sousa");
        Carga l = carga(o, "Luísa Neto");
        assertThat(l.departamento()).isEqualTo("Informática");
        assertThat(l.emCurso()).isEqualTo(2);
        assertThat(l.emPreparacao()).isEqualTo(1);
        assertThat(l.concluidos()).isEqualTo(1);
        assertThat(o.ativos()).isEqualTo(2);
        assertThat(o.acompanhados()).isEqualTo(4);
    }

    @Test
    void orientadorAtivoSemEstagiosEInativoComEstagios() {
        dados.orientador(inst, "Sem estágios");
        long inativo = dados.orientador(inst, "Inativo");
        dados.desativar(inativo);
        estagio(curso, inativo, "CONCLUIDO");
        dados.desativar(dados.orientador(inst, "Inativo sem estágios"));

        Orientadores o = recolher(null);

        assertThat(o.carga()).extracting(Carga::orientador).containsExactlyInAnyOrder("Sem estágios", "Inativo");
        assertThat(carga(o, "Sem estágios").emCurso()).isZero();
        assertThat(o.ativos()).isEqualTo(1);
    }

    @Test
    void porClassificar() {
        long luisa = dados.orientador(inst, "Luísa Neto");
        long s1 = estagio(curso, luisa, "CONCLUIDO");
        dados.relatorioFinal(dados.avaliacao(s1, "EM_CURSO", null, null, null), luisa, "2026-11-25T10:00:00Z"); // 9 dias
        long s2 = estagio(curso, luisa, "CONCLUIDO");
        dados.relatorioFinal(dados.avaliacao(s2, "REABERTA", null, null, null), luisa, "2026-12-01T10:00:00Z"); // 3 dias
        long s3 = estagio(curso, luisa, "CONCLUIDO");
        dados.relatorioFinal(dados.avaliacao(s3, "EM_CURSO", null, null, null), luisa, true); // devolvido
        long s4 = estagio(curso, luisa, "CONCLUIDO");
        dados.relatorioFinal(dados.avaliacao(s4, "FECHADA", "15", "APROVADO", "80"), luisa, "2026-11-01T10:00:00Z");

        Orientadores o = recolher(null);

        Carga l = carga(o, "Luísa Neto");
        assertThat(l.porClassificar()).isEqualTo(2);
        assertThat(l.atrasado()).isTrue();
        assertThat(o.porClassificar()).isEqualTo(2);
        assertThat(o.porClassificarAtrasados()).isEqualTo(1);
        assertThat(o.pendencias()).extracting(PendenciaOrientador::pendencia, PendenciaOrientador::dias, PendenciaOrientador::alerta)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Relatório final por classificar", 9L, true),
                        org.assertj.core.groups.Tuple.tuple("Relatório final por classificar", 3L, false));
    }

    @Test
    void tempoMedioNoPeriodo() {
        long luisa = dados.orientador(inst, "Luísa Neto");
        for (String[] c : new String[][]{{"2026-11-02T10:00:00Z", "2026-11-05T10:00:00Z"}, {"2026-11-10T10:00:00Z", "2026-11-16T10:00:00Z"},
                {"2026-10-01T10:00:00Z", "2026-10-20T10:00:00Z"}}) {
            long s = estagio(curso, luisa, "CONCLUIDO");
            long av = dados.avaliacao(s, "FECHADA", "15", "APROVADO", "80");
            dados.relatorioFinal(av, luisa, c[0]);
            dados.fechadaEm(av, c[1]);
        }

        Orientadores o = recolher(null);

        assertThat(o.tempoMedio()).isEqualByComparingTo(new BigDecimal("4.5"));
        assertThat(carga(o, "Luísa Neto").tempoMedio()).isEqualByComparingTo(new BigDecimal("4.5"));
    }

    @Test
    void horarioPorConfirmar() {
        long ana = dados.orientador(inst, "Ana Paím");
        long externo = estagio(curso, ana, "EM_PREPARACAO");
        long confirmado = estagio(curso, ana, "EM_CURSO");
        dados.horarioConfirmado(confirmado, true);
        long interno = estagio(curso, ana, "EM_CURSO");
        dados.interno(interno);

        Orientadores o = recolher(null);

        assertThat(o.pendencias()).extracting(PendenciaOrientador::orientador, PendenciaOrientador::pendencia, PendenciaOrientador::dias)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Ana Paím", "Horário de estágio externo por confirmar", 45L));
    }

    @Test
    void distribuicaoPorCurso() {
        long luisa = dados.orientador(inst, "Luísa Neto");
        long manuel = dados.orientador(inst, "Manuel Sousa");
        estagio(curso, luisa, "EM_CURSO");
        estagio(curso, manuel, "EM_CURSO");
        estagio(curso, manuel, "EM_PREPARACAO");
        estagio(curso, null, "EM_CURSO");
        estagio(outroCurso, null, "EM_PREPARACAO");
        estagio(curso, luisa, "CONCLUIDO");

        Orientadores o = recolher(null);

        assertThat(o.porCurso()).containsExactly(new CursoOrientadores("Engenharia Informática", 2, 3, 1),
                new CursoOrientadores("Gestão de Empresas", 0, 0, 1));
        assertThat(o.porCurso().getFirst().porOrientador()).isEqualByComparingTo(new BigDecimal("1.5"));
        assertThat(o.semOrientador()).isEqualTo(2);
    }

    @Test
    void filtroCursoOrientadores() {
        long luisa = dados.orientador(inst, "Luísa Neto");
        long manuel = dados.orientador(inst, "Manuel Sousa");
        dados.orientador(inst, "Sem estágios");
        estagio(curso, luisa, "EM_CURSO");
        estagio(outroCurso, manuel, "EM_CURSO");

        Orientadores o = recolher(curso);

        assertThat(o.carga()).extracting(Carga::orientador).containsExactly("Luísa Neto");
        assertThat(o.porCurso()).extracting(CursoOrientadores::curso).containsExactly("Engenharia Informática");
    }

    @Test
    void outraInstituicao() {
        long outra = dados.instituicao();
        long alheio = dados.orientador(outra, "Alheio");
        long c = dados.curso(outra, "Outro");
        dados.estagio(dados.estudante(outra, c, "X"), empresa, alheio, "EM_CURSO", "2026-11-02", "2027-02-28", NO_ANO);

        Orientadores o = recolher(null);

        assertThat(o.carga()).isEmpty();
        assertThat(o.porCurso()).isEmpty();
    }
}
