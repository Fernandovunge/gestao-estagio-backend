package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.relatorios.service.RelatorioHorasService.LinhaHoras;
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
class RelatorioHorasServiceIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_relatorios_horas";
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

    @Autowired private RelatorioHorasService horas;
    @Autowired private JdbcTemplate jdbc;

    private long inst, ano, curso, empresa;

    @BeforeEach
    void preparar() {
        if (dados == null) dados = new DadosCoordenacao(jdbc);
        inst = dados.instituicao();
        ano = dados.ano(inst, "2026-10-01", "2027-07-31");
        curso = dados.curso(inst, "Engenharia Informática");
        empresa = dados.empresa("Kianda Tech");
    }

    private List<LinhaHoras> recolher(Long filtro) {
        return horas.recolher(DadosCoordenacao.ambito(inst, ano, "2026-10-01", "2027-07-31", null, filtro, null));
    }

    private long estagio(String nome, String estado) {
        long e = dados.estudante(inst, curso, nome);
        return dados.estagio(e, empresa, null, estado, "2026-11-02", "2027-01-29", NO_ANO);
    }

    private LinhaHoras unica() {
        List<LinhaHoras> l = recolher(null);
        assertThat(l).hasSize(1);
        return l.getFirst();
    }

    @Test
    void exigidas80() {
        estagio("Ana", "EM_CURSO");
        LinhaHoras l = unica();
        assertThat(l.exigidas()).isEqualByComparingTo("80");
        assertThat(l.estudante()).isEqualTo("Ana");
        assertThat(l.curso()).isEqualTo("Engenharia Informática");
        assertThat(l.entidade()).isEqualTo("Kianda Tech");
        assertThat(l.estado()).isEqualTo("Em curso");
    }

    @Test
    void internoComPlano() {
        dados.planoCurso(curso, "70", "50");
        dados.interno(estagio("Ana", "EM_CURSO"));
        assertThat(unica().exigidas()).isEqualByComparingTo("120");
    }

    @Test
    void internoComPlanoCurto() {
        dados.planoCurso(curso, "60");
        dados.interno(estagio("Ana", "EM_CURSO"));
        assertThat(unica().exigidas()).isEqualByComparingTo("80");
    }

    @Test
    void internoSemPlano() {
        dados.interno(estagio("Ana", "EM_CURSO"));
        assertThat(unica().exigidas()).isEqualByComparingTo("80");
    }

    @Test
    void cumpridasFechada() {
        long s = estagio("Ana", "CONCLUIDO");
        dados.registo(s, "2026-11-02", "8", "VALIDADO");
        dados.avaliacao(s, "FECHADA", "15.0", "APROVADO", "70");
        LinhaHoras l = unica();
        assertThat(l.cumpridas()).isEqualByComparingTo("70");
        assertThat(l.cumprimento()).isEqualTo(88);
        assertThat(l.estado()).isEqualTo("Concluído");
    }

    @Test
    void avaliacaoAbertaUsaODiario() {
        long s = estagio("Ana", "CONCLUIDO");
        dados.registo(s, "2026-11-02", "8", "VALIDADO");
        dados.avaliacao(s, "EM_CURSO", null, null, null);
        assertThat(unica().cumpridas()).isEqualByComparingTo("8");
    }

    @Test
    void cumpridasExterno() {
        long s = estagio("Ana", "CONCLUIDO");
        jdbc.update("update estagio set sem_acompanhamento = true, horas_declaradas = 96 where id = ?", s);
        LinhaHoras l = unica();
        assertThat(l.cumpridas()).isEqualByComparingTo("96");
        assertThat(l.cumprimento()).isEqualTo(100);
        assertThat(l.assiduidade()).isNull();
    }

    @Test
    void cumpridasDiario() {
        long s = estagio("Ana", "EM_CURSO");
        dados.registo(s, "2026-11-02", "8", "VALIDADO");
        dados.registo(s, "2026-11-03", "6", "VALIDADO");
        dados.registo(s, "2026-11-04", "8", "SUBMETIDO");
        LinhaHoras l = unica();
        assertThat(l.cumpridas()).isEqualByComparingTo("14");
        assertThat(l.cumprimento()).isEqualTo(18);
    }

    @Test
    void semEmPreparacaoNemOutrosAnos() {
        estagio("Ana", "EM_PREPARACAO");
        long e = dados.estudante(inst, curso, "Bruno");
        dados.estagio(e, empresa, null, "EM_CURSO", "2026-11-02", "2027-01-29", "2026-09-01T10:00:00Z");
        long outra = dados.instituicao();
        long f = dados.estudante(outra, null, "Carla");
        dados.estagio(f, empresa, null, "EM_CURSO", "2026-11-02", "2027-01-29", NO_ANO);
        assertThat(recolher(null)).isEmpty();
    }

    @Test
    void interrompidoEOrdem() {
        estagio("Bruno", "INTERROMPIDO");
        estagio("Ana", "EM_CURSO");
        assertThat(recolher(null)).extracting(LinhaHoras::estudante).containsExactly("Ana", "Bruno");
        assertThat(recolher(null).get(1).estado()).isEqualTo("Interrompido");
    }

    @Test
    void filtroCurso() {
        estagio("Ana", "EM_CURSO");
        long gestao = dados.curso(inst, "Gestão");
        long e = dados.estudante(inst, gestao, "Bruno");
        dados.estagio(e, empresa, null, "EM_CURSO", "2026-11-02", "2027-01-29", NO_ANO);
        assertThat(recolher(gestao)).extracting(LinhaHoras::estudante).containsExactly("Bruno");
    }

    @Test
    void alertaCumprimento() {
        assertThat(new LinhaHoras("N1", "Ana", "C", "E", "Concluído", new BigDecimal("80"), new BigDecimal("70"), 88, 90.0)
                .alertaCumprimento()).isTrue();
        assertThat(new LinhaHoras("N1", "Ana", "C", "E", "Em curso", new BigDecimal("80"), new BigDecimal("70"), 88, 90.0)
                .alertaCumprimento()).isFalse();
        assertThat(new LinhaHoras("N1", "Ana", "C", "E", "Concluído", new BigDecimal("80"), new BigDecimal("80"), 100, 84.9)
                .alertaAssiduidade()).isTrue();
        assertThat(new LinhaHoras("N1", "Ana", "C", "E", "Concluído", new BigDecimal("80"), new BigDecimal("80"), 100, null)
                .alertaAssiduidade()).isFalse();
    }
}
