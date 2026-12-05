package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa.LinhaMovimento;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Relógio a 2026-11-30 07:00 de Luanda; período de 23 a 29 de novembro (o anterior: 16 a 22). */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "spring.datasource.hikari.connection-init-sql=SET TIME ZONE 'UTC'"})
@Transactional
class RelatorioEmpresaServiceIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_relatorio_empresa";
    private static final LocalDate DE = LocalDate.parse("2026-11-23");
    private static final LocalDate ATE = LocalDate.parse("2026-11-29");

    @TestConfiguration
    static class RelogioFixo {
        @Bean
        @Primary
        Clock relogioFixo() {
            return Clock.fixed(Instant.parse("2026-11-30T06:00:00Z"), ZoneOffset.UTC);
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

    @Autowired private RelatorioEmpresaService dados;
    @Autowired private JdbcTemplate jdbc;

    private DadosRelatorios d;
    private long empresa;
    private long vaga;
    private long inst;
    private long curso;

    @BeforeEach
    void preparar() {
        d = new DadosRelatorios(jdbc);
        inst = d.insutec();
        curso = d.curso(inst, "Engenharia Informática");
        d.ano(inst, "2026-09-01", "2027-07-31");
        empresa = d.empresa("Kianda Tech");
        long ana = d.supervisor(empresa, "Ana Lemos");
        vaga = d.vaga(empresa, "Desenvolvimento Web", "2026-11-20T09:00:00Z", 2);
        for (int i = 0; i < 3; i++) {
            d.candidatura(d.estudante(inst, curso, "Candidato " + i), vaga, "2026-11-22T10:00:00Z", "SUBMETIDA");
        }
        long marta = d.estudante(inst, curso, "Marta Cassule");
        long oferta = d.candidatura(marta, vaga, "2026-11-10T10:00:00Z", "APROVADA");
        d.prazoResposta(oferta, "2026-12-01T10:00:00Z");
        d.historicoCandidatura(oferta, "APROVADA", "2026-11-25T10:00:00Z");

        long joao = d.estudante(inst, curso, "João Mateus");
        long cJoao = d.candidatura(joao, vaga, "2026-11-01T10:00:00Z", "CONFIRMADA");
        long eJoao = d.estagio(joao, empresa, vaga, cJoao, ana, "EM_CURSO", "2026-11-24", "2026-12-31", "2026-11-24");
        d.evento(eJoao, "INICIADO", "2026-11-24T05:05:00Z");
        d.atividade(eJoao, "A", "2026-11-26", "VALIDADA");
        d.atividade(eJoao, "B", "2026-11-27", "NAO_ENTREGUE");
        for (String dia : List.of("2026-11-24", "2026-11-25", "2026-11-26", "2026-11-27")) {
            d.registo(eJoao, dia, "VALIDADO", dia + "T17:00:00Z");
        }

        long paulo = d.estudante(inst, curso, "Paulo Dala");
        long cPaulo = d.candidatura(paulo, vaga, "2026-09-10T10:00:00Z", "CONFIRMADA");
        long ePaulo = d.estagio(paulo, empresa, vaga, cPaulo, ana, "CONCLUIDO", "2026-10-01", "2026-11-25", "2026-10-01");
        d.evento(ePaulo, "CONCLUIDO", "2026-11-26T09:00:00Z");
    }

    @Test
    void pendenciasComPrioridade() {
        RelatorioEmpresa r = dados.recolher(empresa, DE, ATE);

        assertThat(r.nomeEmpresa()).isEqualTo("Kianda Tech");
        assertThat(r.pendencias().get(0)).isEqualTo(new RelatorioEmpresa.Pendencia(
                "Candidaturas sem resposta (3)", "Vaga Desenvolvimento Web", "Pendentes há 8 dias", true));
        assertThat(r.pendencias().get(1)).isEqualTo(new RelatorioEmpresa.Pendencia(
                "Oferta de estágio sem resposta do candidato", "Marta Cassule — Desenvolvimento Web", "Expira a 1 dez. 2026", true));
        assertThat(r.sintese().pendencias()).isEqualTo(r.pendencias().size());
        assertThat(r.sintese().pendenciasProximas()).isEqualTo(1);
    }

    @Test
    void estagioComAtividadeEmAtraso() {
        RelatorioEmpresa r = dados.recolher(empresa, DE, ATE);

        RelatorioEmpresa.LinhaEstagio l = r.estagios().get(0);
        assertThat(l.estagiario()).isEqualTo("João Mateus");
        assertThat(l.supervisor()).isEqualTo("Ana Lemos");
        assertThat(l.estado()).isEqualTo("Em curso");
        assertThat(l.observacao()).isEqualTo("1 atividade fora do prazo");
        assertThat(r.sintese().emCurso()).isEqualTo(1);
        assertThat(r.sintese().iniciados()).isEqualTo(1);
        assertThat(r.sintese().concluidos()).isEqualTo(1);
    }

    @Test
    void movimentoPeriodoAnteriorEAno() {
        RelatorioEmpresa r = dados.recolher(empresa, DE, ATE);

        assertThat(linha(r, "Candidaturas recebidas")).isEqualTo(new LinhaMovimento("Candidaturas recebidas", "0", "3", "6"));
        assertThat(linha(r, "Estágios iniciados")).isEqualTo(new LinhaMovimento("Estágios iniciados", "1", "0", "2"));
        assertThat(linha(r, "Estágios concluídos")).isEqualTo(new LinhaMovimento("Estágios concluídos", "1", "0", "1"));
        assertThat(linha(r, "Estágios interrompidos")).isEqualTo(new LinhaMovimento("Estágios interrompidos", "0", "0", "0"));
        assertThat(linha(r, "Vagas publicadas / encerradas")).isEqualTo(new LinhaMovimento("Vagas publicadas / encerradas", "0 / 0", "1 / 0", "1 / 0"));
        assertThat(r.vagas()).containsExactly(new RelatorioEmpresa.LinhaVaga("Desenvolvimento Web", "Informática", 6, 0, 3, 2, 0));
    }

    @Test
    void contaPeloDiaDeLuanda() {
        // 23:30 UTC de 22/11 = 00:30 de 23/11 em Luanda: conta no período.
        d.candidatura(d.estudante(inst, curso, "Noturno"), vaga, "2026-11-22T23:30:00Z", "SUBMETIDA");
        assertThat(linha(dados.recolher(empresa, DE, ATE), "Candidaturas recebidas").periodo()).isEqualTo("1");
    }

    @Test
    void empresaSemAtividade() {
        long vazia = d.empresa("Sem Nada");
        RelatorioEmpresa r = dados.recolher(vazia, DE, ATE);

        assertThat(r.pendencias()).isEmpty();
        assertThat(r.estagios()).isEmpty();
        assertThat(r.vagas()).isEmpty();
        assertThat(r.sintese()).isEqualTo(new RelatorioEmpresa.Sintese(0, 0, 0, 0, 0, 0));
        assertThat(r.movimento()).allSatisfy(m -> assertThat(m.periodo()).isIn("0", "0 / 0"));
    }

    private static LinhaMovimento linha(RelatorioEmpresa r, String indicador) {
        return r.movimento().stream().filter(m -> m.indicador().equals(indicador)).findFirst().orElseThrow();
    }

    @Test
    void antiguidadeContaAteAoDiaDaEmissaoMesmoNumPeriodoPassado() {
        RelatorioEmpresa r = dados.recolher(empresa, LocalDate.parse("2026-11-02"), LocalDate.parse("2026-11-08"));

        assertThat(r.pendencias().get(0).prazo()).isEqualTo("Pendentes há 8 dias");
    }

    @Test
    void estagiosDoPeriodoComAreaVagaEDepartamento() {
        long joao = jdbc.queryForObject("select s.id from estagio s join usuario u on u.id = s.estudante_id where u.nome_completo = 'João Mateus'",
                Long.class);
        jdbc.update("insert into plano_estagio (estagio_id, departamento) values (?, 'Desenvolvimento de software')", joao);

        RelatorioEmpresa r = dados.recolher(empresa, DE, ATE);

        assertThat(r.estagios()).extracting(RelatorioEmpresa.LinhaEstagio::estagiario, RelatorioEmpresa.LinhaEstagio::area,
                        RelatorioEmpresa.LinhaEstagio::estagio, RelatorioEmpresa.LinhaEstagio::estado)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("João Mateus", "Informática", "Desenvolvimento Web — Desenvolvimento de software", "Em curso"),
                        org.assertj.core.groups.Tuple.tuple("Paulo Dala", "Informática", "Desenvolvimento Web", "Concluído"));
        RelatorioEmpresa.LinhaEstagio paulo = r.estagios().get(1);
        assertThat(paulo.inicio()).isEqualTo(LocalDate.parse("2026-10-01"));
        assertThat(paulo.fim()).isEqualTo(LocalDate.parse("2026-11-25"));
        assertThat(paulo.observacao()).isEqualTo("—");
    }

    @Test
    void terminadoForaDoPeriodoNaoEntra() {
        RelatorioEmpresa r = dados.recolher(empresa, LocalDate.parse("2026-11-16"), LocalDate.parse("2026-11-22"));
        assertThat(r.estagios()).extracting(RelatorioEmpresa.LinhaEstagio::estagiario).doesNotContain("Paulo Dala");
    }
}
