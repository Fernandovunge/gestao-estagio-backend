package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.relatorios.service.RelatorioEntidadesService.LinhaEntidade;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "spring.datasource.hikari.connection-init-sql=SET TIME ZONE 'UTC'"})
class RelatorioEntidadesServiceIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_relatorios_entidades";
    private static final String NO_ANO = "2026-10-20T10:00:00Z";
    private static final String ANTES = "2026-09-20T10:00:00Z";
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

    @Autowired private RelatorioEntidadesService entidades;
    @Autowired private JdbcTemplate jdbc;

    private long inst, ano, curso;

    @BeforeEach
    void preparar() {
        if (dados == null) dados = new DadosCoordenacao(jdbc);
        inst = dados.instituicao();
        ano = dados.ano(inst, "2026-10-01", "2027-07-31");
        curso = dados.curso(inst, "Engenharia Informática");
    }

    private List<LinhaEntidade> recolher(Long filtro) {
        return entidades.recolher(DadosCoordenacao.ambito(inst, ano, "2026-10-01", "2027-07-31", null, filtro, null));
    }

    private LinhaEntidade de(List<LinhaEntidade> l, String nome) {
        return l.stream().filter(x -> x.entidade().equals(nome)).findFirst().orElseThrow();
    }

    private void estagio(long empresa, long cursoEst, String estado, String confirmado) {
        long e = dados.estudante(inst, cursoEst, "E");
        dados.estagio(e, empresa, null, estado, "2026-11-02", "2027-01-29", confirmado);
    }

    @Test
    void vagasDoAno() {
        long k = dados.empresa("Kianda Tech " + inst);
        dados.setor(k, "Tecnologia", "APROVADA");
        dados.vaga(k, NO_ANO, 2, "PUBLICADA");
        dados.vaga(k, "2027-02-01T10:00:00Z", 3, "ENCERRADA");
        dados.vaga(k, ANTES, 5, "PUBLICADA");
        dados.vaga(k, null, 4, "RASCUNHO");
        LinhaEntidade l = de(recolher(null), "Kianda Tech " + inst);
        assertThat(l.setor()).isEqualTo("Tecnologia");
        assertThat(l.vagas()).isEqualTo(2);
        assertThat(l.lugares()).isEqualTo(5);
        assertThat(l.estagios()).isZero();
    }

    @Test
    void estagiosDoAno() {
        long k = dados.empresa("Banco Sol " + inst);
        estagio(k, curso, "EM_CURSO", NO_ANO);
        estagio(k, curso, "CONCLUIDO", NO_ANO);
        estagio(k, curso, "EM_PREPARACAO", NO_ANO);
        estagio(k, curso, "CONCLUIDO", ANTES);
        List<LinhaEntidade> l = recolher(null);
        LinhaEntidade b = de(l, "Banco Sol " + inst);
        assertThat(b.estagios()).isEqualTo(3);
        assertThat(b.emCurso()).isEqualTo(1);
        assertThat(b.concluidos()).isEqualTo(1);
        assertThat(b.vagas()).isZero();
    }

    @Test
    void externa() {
        long x = dados.empresa("Externa " + inst);
        dados.setor(x, null, "EXTERNA");
        estagio(x, curso, "CONCLUIDO", NO_ANO);
        LinhaEntidade l = de(recolher(null), "Externa " + inst);
        assertThat(l.vagas()).isNull();
        assertThat(l.lugares()).isNull();
        assertThat(l.estagios()).isEqualTo(1);
    }

    @Test
    void filtroCurso() {
        long gestao = dados.curso(inst, "Gestão");
        long k = dados.empresa("Kianda " + inst);
        long paraEi = dados.vaga(k, NO_ANO, 1, "PUBLICADA");
        dados.alvo(paraEi, curso);
        long paraGestao = dados.vaga(k, NO_ANO, 2, "PUBLICADA");
        dados.alvo(paraGestao, gestao);
        dados.vaga(k, NO_ANO, 4, "PUBLICADA");
        estagio(k, curso, "EM_CURSO", NO_ANO);
        estagio(k, gestao, "EM_CURSO", NO_ANO);

        LinhaEntidade ei = de(recolher(curso), "Kianda " + inst);
        assertThat(ei.vagas()).isEqualTo(2);
        assertThat(ei.lugares()).isEqualTo(5);
        assertThat(ei.estagios()).isEqualTo(1);
        LinhaEntidade todos = de(recolher(null), "Kianda " + inst);
        assertThat(todos.vagas()).isEqualTo(3);
        assertThat(todos.estagios()).isEqualTo(2);
    }

    @Test
    void vagaSoParaOutraInstituicao() {
        long outra = dados.instituicao();
        long cursoOutra = dados.curso(outra, "Direito");
        long k = dados.empresa("Só Outra " + inst);
        long v = dados.vaga(k, NO_ANO, 1, "PUBLICADA");
        dados.alvo(v, cursoOutra);
        assertThat(recolher(null)).extracting(LinhaEntidade::entidade).doesNotContain("Só Outra " + inst);
    }

    @Test
    void ordem() {
        long a = dados.empresa("Alfa " + inst);
        long b = dados.empresa("Beta " + inst);
        long c = dados.empresa("Gama " + inst);
        estagio(b, curso, "EM_CURSO", NO_ANO);
        estagio(b, curso, "EM_CURSO", NO_ANO);
        estagio(c, curso, "EM_CURSO", NO_ANO);
        dados.vaga(a, NO_ANO, 1, "PUBLICADA");
        List<String> nomes = recolher(null).stream().map(LinhaEntidade::entidade)
                .filter(n -> n.endsWith(" " + inst)).toList();
        assertThat(nomes).containsExactly("Beta " + inst, "Gama " + inst, "Alfa " + inst);
    }

    @Test
    void outraInstituicao() {
        long k = dados.empresa("Partilhada " + inst);
        long outra = dados.instituicao();
        long e = dados.estudante(outra, null, "Alheio");
        dados.estagio(e, k, null, "EM_CURSO", "2026-11-02", "2027-01-29", NO_ANO);
        assertThat(recolher(null)).extracting(LinhaEntidade::entidade).doesNotContain("Partilhada " + inst);
    }
}
