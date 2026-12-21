package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.relatorios.service.RelatorioSemEstagioService.LinhaAlerta;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "spring.datasource.hikari.connection-init-sql=SET TIME ZONE 'UTC'"})
class RelatorioSemEstagioServiceIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_relatorios_sem_estagio";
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

    @Autowired private RelatorioSemEstagioService semEstagio;
    @Autowired private JdbcTemplate jdbc;

    private long inst, ano, informatica, empresa, vaga, tipo;

    @BeforeEach
    void preparar() {
        if (dados == null) dados = new DadosCoordenacao(jdbc);
        inst = dados.instituicao();
        ano = dados.ano(inst, "2026-10-01", "2027-07-31");
        informatica = dados.curso(inst, "Engenharia Informática");
        empresa = dados.empresa("Kianda Tech");
        vaga = dados.vaga(empresa);
        tipo = dados.tipoDocumento(inst);
    }

    /** Candidaturas até 14 nov. 2026 (alertas a partir de 15 nov.); emitido a 4 dez. 2026. */
    private List<LinhaAlerta> recolher(String fimCandidaturas) {
        return semEstagio.recolher(DadosCoordenacao.ambito(inst, ano, "2026-10-01", "2027-07-31", fimCandidaturas, null, null));
    }

    private Map<String, String> motivos() {
        return recolher("2026-11-14").stream().collect(Collectors.toMap(LinhaAlerta::estudante, LinhaAlerta::motivo));
    }

    @Test
    void cadaMotivo() {
        long pedido = dados.estudante(inst, informatica, "Pedido");
        dados.pedidoExterno(pedido, "PENDENTE", NO_ANO);
        dados.documento(pedido, tipo, "REJEITADO", NO_ANO);
        long rejeitado = dados.estudante(inst, informatica, "Rejeitado");
        dados.documento(rejeitado, tipo, "REJEITADO", NO_ANO);
        dados.candidatura(rejeitado, vaga, NO_ANO, "SUBMETIDA");
        dados.documento(dados.estudante(inst, informatica, "Por validar"), tipo, "PENDENTE", NO_ANO);
        long validado = dados.estudante(inst, informatica, "Sem candidaturas");
        dados.documento(validado, tipo, "VALIDADO", NO_ANO);
        long comCandidaturas = dados.estudante(inst, informatica, "Com candidaturas");
        dados.candidatura(comCandidaturas, vaga, NO_ANO, "NAO_SELECIONADA");

        assertThat(motivos()).containsExactlyInAnyOrderEntriesOf(Map.of(
                "Pedido", "Pedido de estágio externo por aprovar",
                "Rejeitado", "Documentos rejeitados",
                "Por validar", "Documentos por validar",
                "Sem candidaturas", "Sem candidaturas",
                "Com candidaturas", "Candidaturas sem oferta aceite"));
        assertThat(RelatorioSemEstagioService.MOTIVOS).containsExactly("Pedido de estágio externo por aprovar", "Documentos rejeitados",
                "Documentos por validar", "Sem candidaturas", "Candidaturas sem oferta aceite");
    }

    @Test
    void antesDaPreparacao() {
        dados.estudante(inst, informatica, "Ana");

        assertThat(recolher("2027-01-14")).isEmpty();
        assertThat(recolher("2026-12-03")).hasSize(1);
    }

    @Test
    void semEtapaPreparacao() {
        dados.estudante(inst, informatica, "Ana");

        assertThat(recolher(null)).hasSize(1);
    }

    @Test
    void candidaturasDoAno() {
        long e = dados.estudante(inst, informatica, "Ana");
        dados.candidatura(e, vaga, NO_ANO, "NAO_SELECIONADA");
        dados.candidatura(e, dados.vaga(empresa), "2026-11-03T10:00:00Z", "SUBMETIDA");
        dados.candidatura(e, dados.vaga(empresa), "2026-06-01T10:00:00Z", "NAO_SELECIONADA");

        assertThat(recolher("2026-11-14")).extracting(LinhaAlerta::candidaturas).containsExactly(2);
    }

    @Test
    void ultimaAtividade() {
        long e = dados.estudante(inst, informatica, "Ana");
        dados.candidatura(e, vaga, "2026-10-20T10:00:00Z", "NAO_SELECIONADA");
        dados.documento(e, tipo, "VALIDADO", "2026-11-02T08:00:00Z");
        dados.pedidoExterno(e, "REJEITADO", "2026-10-25T10:00:00Z");
        dados.estudante(inst, informatica, "Bia");

        List<LinhaAlerta> l = recolher("2026-11-14");
        assertThat(l.get(0).ultimaAtividade()).isEqualTo(Instant.parse("2026-11-02T08:00:00Z"));
        assertThat(l.get(1).ultimaAtividade()).isNull();
    }

    @Test
    void comEstagioNaoEntra() {
        long e = dados.estudante(inst, informatica, "Com estágio");
        dados.estagio(e, empresa, null, "EM_PREPARACAO", "2026-11-02", "2027-01-29", NO_ANO);
        long d = dados.estudante(inst, informatica, "Desistiu");
        dados.estagio(d, empresa, null, "INTERROMPIDO", "2026-11-02", "2027-01-29", NO_ANO);
        dados.estudante(inst, informatica, "Sem nada");

        assertThat(recolher("2026-11-14")).extracting(LinhaAlerta::estudante).containsExactly("Sem nada");
    }
}
