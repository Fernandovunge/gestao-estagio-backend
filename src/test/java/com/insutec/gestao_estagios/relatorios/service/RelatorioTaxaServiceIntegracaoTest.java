package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.relatorios.service.RelatorioTaxaService.LinhaCurso;
import com.insutec.gestao_estagios.relatorios.service.RelatorioTaxaService.Taxa;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "spring.datasource.hikari.connection-init-sql=SET TIME ZONE 'UTC'"})
class RelatorioTaxaServiceIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_relatorios_taxa";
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

    @Autowired private RelatorioTaxaService taxa;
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

    private Taxa recolher(Long curso) {
        return taxa.recolher(DadosCoordenacao.ambito(inst, ano, "2026-10-01", "2027-07-31", null, curso, null));
    }

    private void avaliado(long curso, String confirmado, String nota, String resultado) {
        long e = dados.estudante(inst, curso, "E" + nota);
        long s = dados.estagio(e, empresa, null, "CONCLUIDO", "2026-11-02", "2027-01-29", confirmado);
        dados.avaliacao(s, "FECHADA", nota, resultado, "300");
    }

    private void desistente(long curso, String confirmado) {
        long e = dados.estudante(inst, curso, "Desistente");
        dados.estagio(e, empresa, null, "INTERROMPIDO", "2026-11-02", "2027-01-29", confirmado);
    }

    @Test
    void porCurso() {
        avaliado(informatica, "2026-10-20T10:00:00Z", "16.0", "APROVADO");
        avaliado(informatica, "2026-10-20T10:00:00Z", "8.0", "REPROVADO");
        desistente(informatica, "2026-10-20T10:00:00Z");
        avaliado(gestao, "2026-10-20T10:00:00Z", "13.0", "APROVADO");

        Taxa t = recolher(null);
        assertThat(t.porCurso()).extracting(LinhaCurso::curso).containsExactly("Engenharia Informática", "Gestão de Empresas");
        LinhaCurso ei = t.porCurso().get(0);
        assertThat(ei.avaliados()).isEqualTo(2);
        assertThat(ei.aprovados()).isEqualTo(1);
        assertThat(ei.reprovados()).isEqualTo(1);
        assertThat(ei.desistentes()).isEqualTo(1);
        assertThat(ei.taxa()).isEqualTo(50);
        assertThat(ei.media()).isEqualByComparingTo("12.0");
        LinhaCurso total = t.total();
        assertThat(total.avaliados()).isEqualTo(3);
        assertThat(total.taxa()).isEqualTo(67);
        assertThat(total.media()).isEqualByComparingTo("12.3");
    }

    @Test
    void semAvaliadosTaxaNula() {
        desistente(informatica, "2026-10-20T10:00:00Z");

        LinhaCurso ei = recolher(null).porCurso().get(0);
        assertThat(ei.taxa()).isNull();
        assertThat(ei.media()).isNull();
        assertThat(ei.desistentes()).isEqualTo(1);
    }

    @Test
    void evolucao() {
        dados.ano(inst, "2025-10-01", "2026-07-31");
        dados.ano(inst, "2024-10-01", "2025-07-31");
        dados.ano(inst, "2023-10-01", "2024-07-31");
        dados.ano(inst, "2022-10-01", "2023-07-31");
        avaliado(informatica, "2025-11-20T10:00:00Z", "15.0", "APROVADO");
        avaliado(informatica, "2025-11-20T10:00:00Z", "9.0", "REPROVADO");
        avaliado(informatica, "2026-10-20T10:00:00Z", "14.0", "APROVADO");

        Taxa t = recolher(null);
        assertThat(t.anos()).hasSize(4);
        assertThat(t.anos().getLast()).isEqualTo("2026/2027");
        RelatorioTaxaService.Evolucao ei = t.evolucao().get(0);
        assertThat(ei.curso()).isEqualTo("Engenharia Informática");
        assertThat(ei.porAno()).extracting(LinhaCurso::taxa).containsExactly(null, null, 50, 100);
    }

    @Test
    void menosDeTresAnos() {
        dados.ano(inst, "2025-10-01", "2026-07-31");
        avaliado(informatica, "2026-10-20T10:00:00Z", "14.0", "APROVADO");

        Taxa t = recolher(null);
        assertThat(t.anos()).hasSize(2);
        assertThat(t.evolucao().get(0).porAno()).extracting(LinhaCurso::taxa).containsExactly(null, 100);
    }

    @Test
    void filtroCurso() {
        avaliado(informatica, "2026-10-20T10:00:00Z", "14.0", "APROVADO");
        avaliado(gestao, "2026-10-20T10:00:00Z", "13.0", "APROVADO");

        assertThat(recolher(gestao).porCurso()).extracting(LinhaCurso::curso).containsExactly("Gestão de Empresas");
    }
}
