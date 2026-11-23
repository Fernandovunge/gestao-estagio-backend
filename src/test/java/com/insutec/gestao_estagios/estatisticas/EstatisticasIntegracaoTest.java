package com.insutec.gestao_estagios.estatisticas;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.estatisticas.controller.EstatisticasController;
import com.insutec.gestao_estagios.estatisticas.dto.EstatisticasAnoResponse;
import com.insutec.gestao_estagios.estatisticas.dto.EstatisticasAnoResponse.PorCurso;
import com.insutec.gestao_estagios.estatisticas.service.EstatisticasService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Estatísticas do ano letivo sobre uma base temporária. Ano 2026/2027 = 2026-09-01 a 2027-07-31 (dias de Luanda):
 * em UTC vai de 2026-08-31T23:00Z a 2027-07-31T23:00Z.
 */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "spring.datasource.hikari.connection-init-sql=SET TIME ZONE 'UTC'"})
@Transactional
class EstatisticasIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_estatisticas";

    @TestConfiguration
    static class RelogioFixo {
        @Bean
        @Primary
        Clock relogioFixo() {
            return Clock.fixed(Instant.parse("2026-11-10T10:00:00Z"), ZoneOffset.UTC);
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

    @Autowired private EstatisticasService servico;
    @Autowired private EstatisticasController controlador;
    @Autowired private JdbcTemplate jdbc;

    private DadosEstatisticas d;
    private long insutec;
    private long ei;
    private long ge;
    private long ano;
    private long anoAnterior;
    private long empresa;
    private Authentication coord;

    @BeforeEach
    void preparar() {
        d = new DadosEstatisticas(jdbc);
        insutec = d.insutec();
        ei = d.curso(insutec, "Engenharia Informática");
        ge = d.curso(insutec, "Gestão de Empresas");
        ano = d.ano(insutec, "2026/2027", "2026-09-01", "2027-07-31", true);
        anoAnterior = d.ano(insutec, "2025/2026", "2025-09-01", "2026-07-31", false);
        empresa = d.empresa("Tech Angola", "APROVADA");
        coord = autenticacao(d.usuario("INSTITUICAO", insutec), "INSTITUICAO");
    }

    @AfterEach
    void limparSeguranca() {
        SecurityContextHolder.clearContext();
    }

    private EstatisticasAnoResponse doAno() {
        return servico.doAno(ano, coord);
    }

    private PorCurso curso(EstatisticasAnoResponse r, long id) {
        return r.porCurso().stream().filter(c -> c.cursoId() == id).findFirst().orElseThrow();
    }

    @Test
    void procurouSemConseguirNaoEColocado() {
        d.colocado(insutec, ei, empresa, "2026-10-01T09:00:00Z", "2026-10-11T09:00:00Z", "EM_CURSO");
        d.colocado(insutec, ei, empresa, "2026-10-02T09:00:00Z", null, null);
        PorCurso c = curso(doAno(), ei);
        assertThat(c.procuraram()).isEqualTo(2);
        assertThat(c.colocados()).isEqualTo(1);
        assertThat(c.taxaColocacao()).isEqualTo(50.0);
        PorCurso g = curso(doAno(), ge);
        assertThat(g.procuraram()).isZero();
        assertThat(g.taxaColocacao()).isNull();
    }

    @Test
    void internoNoFunilNoRankingENaTaxa() {
        long insutecEmpresa = d.empresa("INSUTEC", "INTERNA");
        // Um procurou antes (candidatura) e ficou com um interno; o outro só tem o interno (não procurou).
        long procurou = d.estudante(insutec, ei);
        d.candidatura(procurou, d.vaga(empresa), "2026-10-01T09:00:00Z", "RETIRADA");
        d.estagioInterno(procurou, insutecEmpresa, "2026-10-05T09:00:00Z", "EM_CURSO");
        d.estagioInterno(d.estudante(insutec, ei), insutecEmpresa, "2026-10-06T09:00:00Z", "EM_PREPARACAO");

        var r = doAno();
        assertThat(r.funil().internos()).isEqualTo(2);
        assertThat(r.resumo().procuraram()).isEqualTo(1);
        assertThat(r.resumo().colocados()).isEqualTo(1);
        assertThat(r.empresas().top()).filteredOn(t -> t.empresaId() == insutecEmpresa).singleElement().satisfies(t -> {
            assertThat(t.interna()).isTrue();
            assertThat(t.externa()).isFalse();
            assertThat(t.estagiarios()).isEqualTo(2);
        });
    }

    @Test
    void colocadoPorEstagioExterno() {
        long e = d.estudante(insutec, ei);
        d.pedidoExterno(e, "2026-10-01T09:00:00Z", "APROVADO");
        d.estagioExterno(e, d.empresa("Externa Lda", "EXTERNA"), "2026-10-05T09:00:00Z", "EM_CURSO");
        PorCurso c = curso(doAno(), ei);
        assertThat(c.procuraram()).isEqualTo(1);
        assertThat(c.colocados()).isEqualTo(1);
        assertThat(c.diasAteEstagio()).isEqualTo(4);
    }

    @Test
    void pedidoExternoCanceladoNaoConta() {
        d.pedidoExterno(d.estudante(insutec, ei), "2026-10-01T09:00:00Z", "CANCELADO");
        assertThat(doAno().resumo().procuraram()).isZero();
    }

    @Test
    void candidaturaForaDoPeriodoNaoConta() {
        d.colocado(insutec, ei, empresa, "2026-08-31T22:59:59Z", null, null); // 31/08 23:59 em Luanda
        d.colocado(insutec, ei, empresa, "2026-08-31T23:00:00Z", null, null); // 01/09 00:00 em Luanda
        assertThat(doAno().resumo().procuraram()).isEqualTo(1);
    }

    @Test
    void estudanteDeOutraInstituicaoNaoConta() {
        long outra = d.instituicao("Outra");
        d.colocado(outra, d.curso(outra, "Direito"), empresa, "2026-10-01T09:00:00Z", "2026-10-03T09:00:00Z", "EM_CURSO");
        EstatisticasAnoResponse r = doAno();
        assertThat(r.resumo().procuraram()).isZero();
        assertThat(r.porCurso()).extracting(PorCurso::nome).containsExactly("Engenharia Informática", "Gestão de Empresas");
    }

    @Test
    void estudanteComVariasProcurasContaUmaVez() {
        long e = d.estudante(insutec, ei);
        d.candidatura(e, d.vaga(empresa), "2026-10-01T09:00:00Z", "NAO_SELECIONADA");
        long v = d.vaga(empresa);
        long c = d.candidatura(e, v, "2026-10-03T09:00:00Z", "CONFIRMADA");
        d.pedidoExterno(e, "2026-10-02T09:00:00Z", "REJEITADO");
        d.estagio(e, empresa, v, c, "2026-10-11T09:00:00Z", "EM_CURSO");
        EstatisticasAnoResponse r = doAno();
        assertThat(r.resumo().procuraram()).isEqualTo(1);
        assertThat(r.resumo().colocados()).isEqualTo(1);
        assertThat(r.resumo().diasAteEstagio()).isEqualTo(10); // desde a primeira procura (01/10)
    }

    @Test
    void confirmadoForaDoPeriodoNaoEColocado() {
        d.colocado(insutec, ei, empresa, "2027-07-20T09:00:00Z", "2027-08-05T09:00:00Z", "EM_CURSO");
        EstatisticasAnoResponse r = doAno();
        assertThat(r.resumo().procuraram()).isEqualTo(1);
        assertThat(r.resumo().colocados()).isZero();
    }

    @Test
    void medianaDosDiasComNumeroImparEPar() {
        d.colocado(insutec, ei, empresa, "2026-10-01T09:00:00Z", "2026-10-11T09:00:00Z", "EM_CURSO"); // 10
        d.colocado(insutec, ei, empresa, "2026-10-01T09:00:00Z", "2026-10-21T09:00:00Z", "EM_CURSO"); // 20
        d.colocado(insutec, ei, empresa, "2026-10-01T09:00:00Z", "2026-11-10T09:00:00Z", "EM_CURSO"); // 40
        assertThat(doAno().resumo().diasAteEstagio()).isEqualTo(20);
        d.colocado(insutec, ge, empresa, "2026-10-01T09:00:00Z", "2026-11-20T09:00:00Z", "EM_CURSO"); // 50
        EstatisticasAnoResponse r = doAno();
        assertThat(r.resumo().diasAteEstagio()).isEqualTo(30);
        assertThat(curso(r, ei).diasAteEstagio()).isEqualTo(20);
    }

    @Test
    void interrupcoesETaxa() {
        d.colocado(insutec, ei, empresa, "2026-10-01T09:00:00Z", "2026-10-05T09:00:00Z", "EM_CURSO");
        d.colocado(insutec, ei, empresa, "2026-10-01T09:00:00Z", "2026-10-05T09:00:00Z", "EM_CURSO");
        d.colocado(insutec, ei, empresa, "2026-10-01T09:00:00Z", "2026-10-05T09:00:00Z", "CONCLUIDO");
        d.colocado(insutec, ei, empresa, "2026-10-01T09:00:00Z", "2026-10-05T09:00:00Z", "INTERROMPIDO");
        EstatisticasAnoResponse r = doAno();
        assertThat(r.resumo().interrupcoes()).isEqualTo(1);
        assertThat(r.resumo().taxaInterrupcao()).isEqualTo(25.0);
        assertThat(curso(r, ei).interrupcoes()).isEqualTo(1);
    }

    @Test
    void anoSemDados() {
        EstatisticasAnoResponse r = servico.doAno(anoAnterior, coord);
        assertThat(r.anoLetivo().designacao()).isEqualTo("2025/2026");
        assertThat(r.resumo().procuraram()).isZero();
        assertThat(r.resumo().taxaColocacao()).isNull();
        assertThat(r.resumo().diasAteEstagio()).isNull();
        assertThat(r.resumo().notaMedia()).isNull();
        assertThat(r.porCurso()).hasSize(2);
    }

    @Test
    void semAnoUsaOAtivo() {
        assertThat(servico.doAno(null, coord).anoLetivo().id()).isEqualTo(ano);
    }

    @Test
    void semAnoAtivo() {
        jdbc.update("update ano_letivo set ativo = false");
        EstatisticasAnoResponse r = servico.doAno(null, coord);
        assertThat(r.anoLetivo()).isNull();
        assertThat(r.resumo().procuraram()).isZero();
        assertThat(r.porCurso()).isEmpty();
    }

    @Test
    void anoDeOutraInstituicao404() {
        long outra = d.instituicao("Outra");
        long anoOutra = d.ano(outra, "2026/2027", "2026-09-01", "2027-07-31", true);
        assertThatThrownBy(() -> servico.doAno(anoOutra, coord)).isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("Ano letivo não encontrado.");
    }

    @Test
    void estudanteNaoTemAcesso() {
        Authentication estudante = autenticacao(d.estudante(insutec, ei), "ESTUDANTE");
        SecurityContextHolder.getContext().setAuthentication(estudante);
        assertThatThrownBy(() -> controlador.coordenacao(ano, estudante)).isInstanceOf(AuthorizationDeniedException.class);
    }

    @Test
    void coordenacaoTemAcesso() {
        SecurityContextHolder.getContext().setAuthentication(coord);
        assertThat(controlador.coordenacao(ano, coord).anoLetivo().id()).isEqualTo(ano);
    }

    // ── Funil e empresas ──

    @Test
    void funilContaQuemPassouAosNiveisSeguintes() {
        long[] c = new long[5];
        for (int k = 0; k < 5; k++) c[k] = d.candidatura(d.estudante(insutec, ei), d.vaga(empresa), "2026-10-01T09:00:00Z", "SUBMETIDA");
        d.historico(c[0], "EM_ENTREVISTA", "2026-10-02T09:00:00Z");
        d.historico(c[0], "APROVADA", "2026-10-03T09:00:00Z");
        d.historico(c[0], "CONFIRMADA", "2026-10-04T09:00:00Z");
        d.historico(c[1], "EM_ENTREVISTA", "2026-10-02T09:00:00Z");
        d.historico(c[1], "APROVADA", "2026-10-03T09:00:00Z");
        d.historico(c[2], "EM_ENTREVISTA", "2026-10-02T09:00:00Z");
        d.historico(c[3], "APROVADA", "2026-10-03T09:00:00Z");
        d.candidatura(d.estudante(insutec, ei), d.vaga(empresa), "2026-08-01T09:00:00Z", "SUBMETIDA"); // ano anterior
        var f = doAno().funil();
        assertThat(f.submetidas()).isEqualTo(5);
        assertThat(f.entrevista()).isEqualTo(4);
        assertThat(f.oferta()).isEqualTo(3);
        assertThat(f.confirmadas()).isEqualTo(1);
    }

    @Test
    void externosAprovadosNoFunil() {
        d.pedidoExterno(d.estudante(insutec, ei), "2026-10-01T09:00:00Z", "APROVADO");
        d.pedidoExterno(d.estudante(insutec, ei), "2026-10-02T09:00:00Z", "APROVADO");
        d.pedidoExterno(d.estudante(insutec, ei), "2026-10-03T09:00:00Z", "REJEITADO");
        assertThat(doAno().funil().externosAprovados()).isEqualTo(2);
    }

    @Test
    void empresasDoAno() {
        long kianda = d.empresa("Kianda Software", "APROVADA");
        long beta = d.empresa("Beta", "APROVADA");
        long externa = d.empresa("Externa Lda", "EXTERNA");
        long s1 = d.colocado(insutec, ei, empresa, "2026-10-01T09:00:00Z", "2026-10-05T09:00:00Z", "CONCLUIDO");
        d.colocado(insutec, ei, empresa, "2026-10-01T09:00:00Z", "2026-10-05T09:00:00Z", "EM_CURSO");
        d.colocado(insutec, ei, empresa, "2026-10-01T09:00:00Z", "2026-10-05T09:00:00Z", "EM_CURSO");
        d.colocado(insutec, ei, kianda, "2026-10-01T09:00:00Z", "2026-10-05T09:00:00Z", "EM_CURSO");
        d.colocado(insutec, ei, beta, "2026-10-01T09:00:00Z", "2026-10-05T09:00:00Z", "EM_CURSO");
        d.estagioExterno(d.estudante(insutec, ei), externa, "2026-10-06T09:00:00Z", "EM_CURSO");
        d.colocado(insutec, ei, kianda, "2025-10-01T09:00:00Z", "2025-10-05T09:00:00Z", "CONCLUIDO"); // outro ano
        d.avaliacao(s1, "FECHADA", 15.4, "APROVADO", 200.0);
        var e = doAno().empresas();
        assertThat(e.total()).isEqualTo(4);
        assertThat(e.top()).extracting(t -> t.nome() + ":" + t.estagiarios())
                .containsExactly("Tech Angola:3", "Beta:1", "Externa Lda:1", "Kianda Software:1");
        assertThat(e.top().get(0).notaMedia()).isEqualTo(15.4);
        assertThat(e.top().get(1).notaMedia()).isNull();
        assertThat(e.top().get(2).externa()).isTrue();
        assertThat(e.top().get(0).externa()).isFalse();
    }

    @Test
    void topLimitadoA10() {
        for (int k = 0; k < 12; k++) {
            d.colocado(insutec, ei, d.empresa("Empresa " + (char) ('A' + k), "APROVADA"), "2026-10-01T09:00:00Z", "2026-10-05T09:00:00Z", "EM_CURSO");
        }
        var e = doAno().empresas();
        assertThat(e.total()).isEqualTo(12);
        assertThat(e.top()).hasSize(10);
    }

    // ── Notas, horas e interrupções ──

    private long estagio(String estado) {
        return d.colocado(insutec, ei, empresa, "2026-10-01T09:00:00Z", "2026-10-05T09:00:00Z", estado);
    }

    @Test
    void notasSoDeAvaliacoesFechadas() {
        d.avaliacao(estagio("CONCLUIDO"), "FECHADA", 9.5, "REPROVADO", 100.0);
        d.avaliacao(estagio("CONCLUIDO"), "FECHADA", 12.0, "APROVADO", 100.0);
        d.avaliacao(estagio("CONCLUIDO"), "FECHADA", 14.4, "APROVADO", 100.0);
        d.avaliacao(estagio("CONCLUIDO"), "FECHADA", 14.6, "APROVADO", 100.0);
        d.avaliacao(estagio("CONCLUIDO"), "FECHADA", 19.0, "APROVADO", 100.0);
        d.avaliacao(estagio("EM_CURSO"), "EM_CURSO", null, null, null);
        EstatisticasAnoResponse r = doAno();
        var n = r.notas();
        assertThat(n.concluidos()).isEqualTo(5);
        assertThat(n.aprovados()).isEqualTo(4);
        assertThat(n.taxaAprovacao()).isEqualTo(80.0);
        assertThat(r.resumo().notaMedia()).isEqualTo(13.9);
        assertThat(curso(r, ei).notaMedia()).isEqualTo(13.9);
        assertThat(curso(r, ge).notaMedia()).isNull();
        assertThat(n.distribuicao()).extracting(x -> x.de() + "-" + x.ate() + ":" + x.total())
                .containsExactly("0.0-9.9:1", "10.0-11.9:0", "12.0-13.9:1", "14.0-15.9:2", "16.0-17.9:0", "18.0-20.0:1");
    }

    @Test
    void avaliacaoReabertaNaoConta() {
        d.avaliacao(estagio("CONCLUIDO"), "REABERTA", 15.0, "APROVADO", 200.0);
        var r = doAno();
        assertThat(r.notas().concluidos()).isZero();
        assertThat(r.notas().taxaAprovacao()).isNull();
        assertThat(r.resumo().notaMedia()).isNull();
        assertThat(r.notas().distribuicao()).hasSize(6).allMatch(x -> x.total() == 0);
    }

    @Test
    void horas() {
        long a = estagio("CONCLUIDO");
        d.avaliacao(a, "FECHADA", 12.0, "APROVADO", 70.0);
        d.avaliacao(estagio("CONCLUIDO"), "FECHADA", 12.0, "APROVADO", 200.0);
        d.avaliacao(estagio("CONCLUIDO"), "FECHADA", 12.0, "APROVADO", 220.0);
        for (int k = 1; k <= 10; k++) d.registo(a, "2026-10-%02d".formatted(k + 5), k <= 2 ? "DEVOLVIDO" : "VALIDADO");
        var h = doAno().horas();
        assertThat(h.medianaValidadas()).isEqualTo(200.0);
        assertThat(h.abaixo80()).isEqualTo(1);
        assertThat(h.registos()).isEqualTo(10);
        assertThat(h.devolvidos()).isEqualTo(2);
        assertThat(h.taxaDevolvidos()).isEqualTo(20.0);
    }

    @Test
    void interrupcoesPorOrigem() {
        long a = estagio("INTERROMPIDO");
        d.pedidoInterrupcao(a, "EMPRESA", "RECUSADO", "2026-10-10T09:00:00Z");
        d.pedidoInterrupcao(a, "ESTUDANTE", "ACEITE", "2026-10-20T09:00:00Z");
        d.pedidoInterrupcao(estagio("INTERROMPIDO"), "SUPERVISOR", "ACEITE", "2026-10-20T09:00:00Z");
        estagio("INTERROMPIDO"); // coordenação, sem pedido
        d.pedidoInterrupcao(estagio("EM_CURSO"), "ESTUDANTE", "ABERTO", "2026-10-20T09:00:00Z");
        var o = doAno().interrupcoesPorOrigem();
        assertThat(o.estudante()).isEqualTo(1);
        assertThat(o.empresa()).isEqualTo(1);
        assertThat(o.coordenacao()).isEqualTo(1);
    }

    // ── Revisão final ──

    @Test
    void interrompidoQueVoltaAProcurarNaoTemDiasNegativos() {
        long e = d.estudante(insutec, ei);
        long v = d.vaga(empresa);
        long c = d.candidatura(e, v, "2026-07-10T09:00:00Z", "CONFIRMADA"); // ano anterior
        d.estagio(e, empresa, v, c, "2026-09-05T09:00:00Z", "INTERROMPIDO");
        d.candidatura(e, d.vaga(empresa), "2026-11-10T09:00:00Z", "SUBMETIDA"); // volta a procurar
        d.colocado(insutec, ei, empresa, "2026-10-01T09:00:00Z", "2026-10-11T09:00:00Z", "EM_CURSO"); // 10 dias
        EstatisticasAnoResponse r = doAno();
        assertThat(r.resumo().procuraram()).isEqualTo(2);
        assertThat(r.resumo().colocados()).isEqualTo(1);
        assertThat(r.resumo().diasAteEstagio()).isEqualTo(10);
    }

    @Test
    void taxaDeInterrupcaoSobreOsEstagiosDoAno() {
        d.colocado(insutec, ei, empresa, "2026-10-01T09:00:00Z", "2026-10-05T09:00:00Z", "EM_CURSO");
        long e = d.estudante(insutec, ei);
        long v = d.vaga(empresa);
        d.estagio(e, empresa, v, d.candidatura(e, v, "2026-07-10T09:00:00Z", "CONFIRMADA"), "2026-09-05T09:00:00Z", "INTERROMPIDO");
        var r = doAno().resumo();
        assertThat(r.interrupcoes()).isEqualTo(1);
        assertThat(r.taxaInterrupcao()).isEqualTo(50.0); // 1 de 2 estágios do ano (não 1 de 1 colocado)
    }

    @Test
    void cursoDesativadoComDadosContinuaNaTabela() {
        d.colocado(insutec, ge, empresa, "2026-10-01T09:00:00Z", "2026-10-05T09:00:00Z", "EM_CURSO");
        long semDados = d.curso(insutec, "Arquitetura");
        jdbc.update("update curso set ativo = false where id in (?, ?)", ge, semDados);
        EstatisticasAnoResponse r = doAno();
        assertThat(r.porCurso()).extracting(PorCurso::nome).containsExactly("Engenharia Informática", "Gestão de Empresas");
        assertThat(curso(r, ge).colocados()).isEqualTo(1);
    }
}
