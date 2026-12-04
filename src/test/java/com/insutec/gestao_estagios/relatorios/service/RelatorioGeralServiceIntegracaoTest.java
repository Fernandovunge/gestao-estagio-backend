package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.service.RelatorioGeralService.CursoSituacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioGeralService.EntidadeTop;
import com.insutec.gestao_estagios.relatorios.service.RelatorioGeralService.Geral;
import com.insutec.gestao_estagios.relatorios.service.RelatorioGeralService.Movimento;
import com.insutec.gestao_estagios.relatorios.service.RelatorioGeralService.Pendencia;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "spring.datasource.hikari.connection-init-sql=SET TIME ZONE 'UTC'"})
class RelatorioGeralServiceIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_relatorios_geral";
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

    @Autowired private RelatorioGeralService geral;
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

    /** Emitido a 4 dez. 2026; mês {@code mes}. */
    private Geral recolher(String mes, Long filtro) {
        Ambito a = DadosCoordenacao.ambito(inst, ano, "2026-10-01", "2027-07-31", null, filtro, filtro == null ? null : "Curso");
        return geral.recolher(a.comMes(YearMonth.parse(mes)));
    }

    private static Pendencia pendencia(Geral g, String assunto) {
        return g.pendencias().stream().filter(p -> p.assunto().equals(assunto)).findFirst().orElseThrow();
    }

    private static Movimento movimento(Geral g, String indicador) {
        return g.movimento().stream().filter(m -> m.indicador().equals(indicador)).findFirst().orElseThrow();
    }

    private long estagio(long cursoEst, Long orientador, String estado) {
        long e = dados.estudante(inst, cursoEst, "Estudante");
        return dados.estagio(e, empresa, orientador, estado, "2026-11-02", "2027-02-28", "2026-10-20T10:00:00Z");
    }

    @Test
    void pendencias() {
        long tipo = dados.tipoDocumento(inst);
        long e1 = dados.estudante(inst, curso, "A");
        long e2 = dados.estudante(inst, curso, "B");
        dados.documento(e1, tipo, "PENDENTE", "2026-11-28T10:00:00Z"); // 6 dias → Alta
        dados.documento(e2, tipo, "PENDENTE", "2026-12-03T10:00:00Z");
        estagio(curso, null, "EM_PREPARACAO"); // sem orientador, Média
        long orientador = dados.orientador(inst, "Luísa Neto");
        long s = estagio(curso, orientador, "CONCLUIDO");
        long av = dados.avaliacao(s, "EM_CURSO", null, null, null);
        dados.relatorioFinal(av, orientador, "2026-11-25T10:00:00Z"); // 9 dias → Alta
        long devolvido = estagio(curso, orientador, "CONCLUIDO");
        dados.relatorioFinal(dados.avaliacao(devolvido, "EM_CURSO", null, null, null), orientador, true);
        long fechado = estagio(curso, orientador, "CONCLUIDO");
        dados.relatorioFinal(dados.avaliacao(fechado, "FECHADA", "15", "APROVADO", "80"), orientador, "2026-11-20T10:00:00Z");
        long comPedido = estagio(curso, orientador, "EM_CURSO");
        dados.pedidoInterrupcao(comPedido, "ABERTO", "2026-12-02T10:00:00Z");
        dados.pedidoInterrupcao(comPedido, "RECUSADO", "2026-11-02T10:00:00Z");
        dados.pedidoExterno(dados.estudante(inst, curso, "C"), "PENDENTE", "2026-11-30T10:00:00Z");

        Geral g = recolher("2026-11", null);

        assertThat(g.pendencias()).extracting(Pendencia::assunto).containsExactly("Documentos de estudantes por validar",
                "Estágios sem orientador", "Relatórios finais por classificar", "Pedidos de interrupção por decidir",
                "Pedidos de estágio externo por analisar");
        Pendencia docs = pendencia(g, "Documentos de estudantes por validar");
        assertThat(docs.casos()).isEqualTo(2);
        assertThat(docs.referencia()).isEqualTo("2 estudantes");
        assertThat(docs.dias()).isEqualTo(6);
        assertThat(docs.alta()).isTrue();
        assertThat(pendencia(g, "Estágios sem orientador").alta()).isFalse();
        Pendencia rel = pendencia(g, "Relatórios finais por classificar");
        assertThat(rel.casos()).isEqualTo(1);
        assertThat(rel.referencia()).isEqualTo("Luísa Neto");
        assertThat(rel.dias()).isEqualTo(9);
        assertThat(rel.alta()).isTrue();
        Pendencia interrupcao = pendencia(g, "Pedidos de interrupção por decidir");
        assertThat(interrupcao.casos()).isEqualTo(1);
        assertThat(interrupcao.referencia()).isEqualTo("Estudante — Kianda Tech");
        assertThat(interrupcao.alta()).isFalse();
        assertThat(pendencia(g, "Pedidos de estágio externo por analisar").dias()).isEqualTo(4);
        assertThat(pendencia(g, "Pedidos de estágio externo por analisar").alta()).isTrue();
    }

    @Test
    void semOrientadorEmCursoEAlta() {
        estagio(curso, null, "EM_CURSO");
        assertThat(pendencia(recolher("2026-11", null), "Estágios sem orientador").alta()).isTrue();
    }

    @Test
    void semPendencias() {
        assertThat(recolher("2026-11", null).pendencias()).isEmpty();
    }

    @Test
    void porCursoDoMapa() {
        estagio(curso, null, "EM_CURSO");
        estagio(curso, null, "EM_PREPARACAO");
        estagio(outroCurso, null, "CONCLUIDO");
        estagio(outroCurso, null, "INTERROMPIDO");
        dados.estudante(inst, curso, "Sem estágio");

        Geral g = recolher("2026-11", null);

        CursoSituacao info = g.porCurso().stream().filter(c -> c.curso().equals("Engenharia Informática")).findFirst().orElseThrow();
        assertThat(info).isEqualTo(new CursoSituacao("Engenharia Informática", 1, 1, 0, 0, 1));
        CursoSituacao gestao = g.porCurso().stream().filter(c -> c.curso().equals("Gestão de Empresas")).findFirst().orElseThrow();
        assertThat(gestao).isEqualTo(new CursoSituacao("Gestão de Empresas", 0, 0, 1, 1, 0));
        assertThat(g.semEstagio()).isEqualTo(1);
        assertThat(g.emCurso()).isEqualTo(1);
        assertThat(g.entidadesEmCurso()).isEqualTo(1);
    }

    @Test
    void movimentoMesAnteriorAcumulado() {
        long out = estagio(curso, null, "EM_CURSO");
        dados.inicioEfetivo(out, "2026-10-15");
        long nov = estagio(curso, null, "CONCLUIDO");
        dados.inicioEfetivo(nov, "2026-11-03");
        dados.historico(nov, "CONCLUIDO", "2026-11-20T10:00:00Z");
        long interrompido = estagio(curso, null, "INTERROMPIDO");
        dados.historico(interrompido, "INTERROMPIDO", "2026-10-20T10:00:00Z");
        long vaga = dados.vaga(empresa, "2026-11-05T10:00:00Z", 2, "PUBLICADA");
        dados.alvo(vaga, curso);
        dados.candidatura(dados.estudante(inst, curso, "C"), vaga, "2026-11-06T10:00:00Z", "SUBMETIDA");
        dados.candidatura(dados.estudante(inst, curso, "D"), vaga, "2026-10-06T10:00:00Z", "SUBMETIDA");

        Geral g = recolher("2026-11", null);

        assertThat(g.mes()).isEqualTo("Novembro");
        assertThat(g.mesAnterior()).isEqualTo("Outubro");
        assertThat(movimento(g, "Candidaturas submetidas")).isEqualTo(new Movimento("Candidaturas submetidas", 1, 1, 2));
        assertThat(movimento(g, "Estágios iniciados").mes()).isEqualTo(2); // o de nov. por inicio_efetivo e os 2 de data_inicio 2 nov. sem efetivo
        assertThat(movimento(g, "Estágios iniciados").anterior()).isEqualTo(1);
        assertThat(movimento(g, "Estágios concluídos")).isEqualTo(new Movimento("Estágios concluídos", 1, 0, 1));
        assertThat(movimento(g, "Estágios interrompidos")).isEqualTo(new Movimento("Estágios interrompidos", 0, 1, 1));
        assertThat(movimento(g, "Vagas publicadas")).isEqualTo(new Movimento("Vagas publicadas", 1, 0, 1));
        assertThat(g.iniciados()).isEqualTo(2);
        assertThat(g.concluidos()).isEqualTo(1);
        assertThat(g.interrompidos()).isZero();
    }

    @Test
    void primeiroMesSemAnterior() {
        Geral g = recolher("2026-10", null);
        assertThat(g.mesAnterior()).isNull();
        assertThat(movimento(g, "Candidaturas submetidas").anterior()).isNull();
    }

    @Test
    void entidadesTop5() {
        for (int i = 1; i <= 6; i++) {
            long emp = dados.empresa("Empresa " + i);
            for (int j = 0; j < i; j++) {
                long e = dados.estudante(inst, curso, "E");
                long s = dados.estagio(e, emp, null, "EM_CURSO", "2026-11-02", "2027-02-28", "2026-10-20T10:00:00Z");
                if (i == 6 && j == 0) dados.registoSubmetido(s, "2026-12-01");
            }
        }
        dados.vaga(dados.empresa("Sem estágios"));

        Geral g = recolher("2026-11", null);

        assertThat(g.entidades()).extracting(EntidadeTop::entidade).containsExactly("Empresa 6", "Empresa 5", "Empresa 4", "Empresa 3", "Empresa 2");
        assertThat(g.entidades().getFirst().emCurso()).isEqualTo(6);
        assertThat(g.entidades().getFirst().registosPorValidar()).isEqualTo(1);
        assertThat(g.entidades().getFirst().vagasAbertas()).isZero();
    }

    @Test
    void filtroCurso() {
        estagio(curso, null, "EM_CURSO");
        estagio(outroCurso, null, "EM_PREPARACAO");
        Geral g = recolher("2026-11", curso);
        assertThat(g.emCurso()).isEqualTo(1);
        assertThat(pendencia(g, "Estágios sem orientador").casos()).isEqualTo(1);
        assertThat(g.porCurso()).extracting(CursoSituacao::curso).containsExactly("Engenharia Informática");
    }

    @Test
    void outraInstituicao() {
        long outra = dados.instituicao();
        long c = dados.curso(outra, "Outro");
        long e = dados.estudante(outra, c, "Alheio");
        dados.estagio(e, empresa, null, "EM_CURSO", "2026-11-02", "2027-02-28", "2026-10-20T10:00:00Z");
        Geral g = recolher("2026-11", null);
        assertThat(g.emCurso()).isZero();
        assertThat(g.pendencias()).isEmpty();
        assertThat(g.entidades()).isEmpty();
    }
}
