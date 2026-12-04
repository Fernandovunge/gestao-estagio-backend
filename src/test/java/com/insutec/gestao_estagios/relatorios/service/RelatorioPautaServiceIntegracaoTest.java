package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.relatorios.service.RelatorioPautaService.BlocoCurso;
import com.insutec.gestao_estagios.relatorios.service.RelatorioPautaService.LinhaPauta;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "spring.datasource.hikari.connection-init-sql=SET TIME ZONE 'UTC'"})
class RelatorioPautaServiceIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_relatorios_pauta";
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

    @Autowired private RelatorioPautaService pauta;
    @Autowired private JdbcTemplate jdbc;

    private long inst, ano, informatica, gestao, empresa;

    @BeforeEach
    void preparar() {
        if (dados == null) dados = new DadosCoordenacao(jdbc);
        inst = dados.instituicao();
        ano = dados.ano(inst, "2026-10-01", "2027-07-31");
        informatica = dados.curso(inst, "Engenharia Informática");
        gestao = dados.curso(inst, "Gestão de Empresas");
        empresa = dados.empresa("Kianda Tech");
    }

    private List<BlocoCurso> recolher(Long curso) {
        return pauta.recolher(DadosCoordenacao.ambito(inst, ano, "2026-10-01", "2027-07-31", null, curso, null));
    }

    private long concluido(long curso, String nome) {
        long e = dados.estudante(inst, curso, nome);
        return dados.estagio(e, empresa, null, "CONCLUIDO", "2026-11-02", "2027-01-29", "2026-10-20T10:00:00Z");
    }

    private LinhaPauta unica() {
        List<BlocoCurso> blocos = recolher(null);
        assertThat(blocos).hasSize(1);
        assertThat(blocos.get(0).linhas()).hasSize(1);
        return blocos.get(0).linhas().get(0);
    }

    @Test
    void fichaEmEscala20() {
        long a = dados.avaliacao(concluido(informatica, "Ana"), "FECHADA", "16.0", "APROVADO", "320.0");
        dados.ficha(a, "4.5");

        LinhaPauta l = unica();
        assertThat(l.ficha()).isEqualByComparingTo("18.0");
        assertThat(l.horas()).isEqualByComparingTo("320.0");
        assertThat(l.nota()).isEqualByComparingTo("16.0");
        assertThat(l.entidade()).isEqualTo("Kianda Tech");
        assertThat(l.estudante()).isEqualTo("Ana");
        assertThat(l.numero()).startsWith("N");
    }

    @Test
    void relatorioMediaPesada() {
        long a = dados.avaliacao(concluido(informatica, "Ana"), "FECHADA", "14.0", "APROVADO", "320.0");
        dados.criterios(a, 14, 15, 16, 12, 13, 14, 15);

        LinhaPauta l = unica();
        assertThat(l.relatorio()).isEqualByComparingTo("14.1");
        assertThat(l.ficha()).isNull();
    }

    @Test
    void resultados() {
        dados.avaliacao(concluido(informatica, "A Aprovada"), "FECHADA", "15.0", "APROVADO", "300.0");
        dados.avaliacao(concluido(informatica, "B Reprovado"), "FECHADA", "8.0", "REPROVADO", "300.0");
        dados.avaliacao(concluido(informatica, "C Em curso"), "EM_CURSO", null, null, null);
        concluido(informatica, "D Sem avaliação");
        dados.avaliacao(concluido(informatica, "E Reaberta"), "REABERTA", "12.0", "APROVADO", "300.0");
        long f = dados.estudante(inst, informatica, "F Desistente");
        dados.estagio(f, empresa, null, "INTERROMPIDO", "2026-11-02", "2027-01-29", "2026-10-20T10:00:00Z");

        List<LinhaPauta> l = recolher(null).get(0).linhas();
        assertThat(l).extracting(LinhaPauta::resultado)
                .containsExactly("Aprovado", "Reprovado", "Por avaliar", "Por avaliar", "Em revisão", "Desistente");
        assertThat(l).extracting(LinhaPauta::alerta).containsExactly(false, true, false, false, false, false);
        assertThat(l.get(4).nota()).isNull();
    }

    @Test
    void soEstagiosDoAno() {
        long e = dados.estudante(inst, informatica, "Antigo");
        dados.estagio(e, empresa, null, "CONCLUIDO", "2026-03-01", "2026-06-01", "2026-02-10T10:00:00Z");
        long g = dados.estudante(inst, informatica, "Em curso");
        dados.estagio(g, empresa, null, "EM_CURSO", "2026-11-02", "2027-01-29", "2026-10-20T10:00:00Z");
        long h = dados.estudante(inst, informatica, "Fronteira");
        // 31 jul. 2027, 23:30 em Luanda ainda é do ano letivo.
        dados.estagio(h, empresa, null, "CONCLUIDO", "2027-08-01", "2027-09-01", "2027-07-31T22:30:00Z");

        assertThat(recolher(null)).flatExtracting(BlocoCurso::linhas).extracting(LinhaPauta::estudante).containsExactly("Fronteira");
    }

    @Test
    void filtroCursoEOrdem() {
        concluido(gestao, "Gil");
        concluido(informatica, "Zita");
        concluido(informatica, "Bruno");

        List<BlocoCurso> todos = recolher(null);
        assertThat(todos).extracting(BlocoCurso::curso).containsExactly("Engenharia Informática", "Gestão de Empresas");
        assertThat(todos.get(0).linhas()).extracting(LinhaPauta::estudante).containsExactly("Bruno", "Zita");
        assertThat(recolher(gestao)).extracting(BlocoCurso::curso).containsExactly("Gestão de Empresas");
    }

    @Test
    void semCurso() {
        long e = dados.estudante(inst, null, "Sem Curso");
        dados.estagio(e, empresa, null, "CONCLUIDO", "2026-11-02", "2027-01-29", "2026-10-20T10:00:00Z");
        concluido(informatica, "Ana");

        assertThat(recolher(null)).extracting(BlocoCurso::curso).containsExactly("Engenharia Informática", "Sem curso");
    }

    @Test
    void doisEstagios() {
        long e = dados.estudante(inst, informatica, "Rui");
        dados.estagio(e, empresa, null, "INTERROMPIDO", "2026-11-02", "2026-12-01", "2026-10-20T10:00:00Z");
        long s = dados.estagio(e, empresa, null, "CONCLUIDO", "2027-01-04", "2027-03-31", "2026-12-20T10:00:00Z");
        dados.avaliacao(s, "FECHADA", "13.0", "APROVADO", "300.0");

        assertThat(unicoBloco()).extracting(LinhaPauta::resultado).containsExactly("Desistente", "Aprovado");
    }

    @Test
    void outraInstituicaoNaoEntra() {
        long outra = dados.instituicao();
        long c = dados.curso(outra, "Direito");
        long e = dados.estudante(outra, c, "Alheio");
        dados.estagio(e, empresa, null, "CONCLUIDO", "2026-11-02", "2027-01-29", "2026-10-20T10:00:00Z");

        assertThat(recolher(null)).isEmpty();
    }

    private List<LinhaPauta> unicoBloco() {
        List<BlocoCurso> b = recolher(null);
        assertThat(b).hasSize(1);
        return b.get(0).linhas();
    }

    @SuppressWarnings("unused")
    private static BigDecimal n(String v) {
        return new BigDecimal(v);
    }
}
