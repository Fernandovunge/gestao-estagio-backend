package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.relatorios.service.RelatorioDocumentacaoService.Documentacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioDocumentacaoService.LinhaDocumentacao;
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
class RelatorioDocumentacaoServiceIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_relatorios_documentacao";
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

    @Autowired private RelatorioDocumentacaoService documentacao;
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

    private Documentacao recolher() {
        return documentacao.recolher(DadosCoordenacao.ambito(inst, ano, "2026-10-01", "2027-07-31", null, null, null));
    }

    private LinhaDocumentacao de(Documentacao d, String nome) {
        return d.linhas().stream().filter(l -> l.estudante().equals(nome)).findFirst().orElseThrow();
    }

    @Test
    void estadosDosDocumentos() {
        long bi = dados.tipoDocumento(inst, "Bilhete de identidade", true, true);
        long cv = dados.tipoDocumento(inst, "Currículo", false, true);
        long ana = dados.estudante(inst, curso, "Ana");
        long bruno = dados.estudante(inst, curso, "Bruno");
        long carla = dados.estudante(inst, curso, "Carla");
        dados.documento(ana, bi, "VALIDADO", NO_ANO);
        dados.documento(ana, cv, "PENDENTE", NO_ANO);
        dados.documento(bruno, bi, "REJEITADO", NO_ANO);

        Documentacao d = recolher();
        assertThat(d.tipos()).containsExactly("Bilhete de identidade", "Currículo");
        assertThat(de(d, "Ana").documentos()).containsExactly("Validado", "Por validar");
        assertThat(de(d, "Bruno").documentos()).containsExactly("Rejeitado", "—");
        assertThat(de(d, "Carla").documentos()).containsExactly("Em falta", "—");
        assertThat(de(d, "Ana").numero()).isEqualTo("N" + ana);
        assertThat(de(d, "Ana").curso()).isEqualTo("Engenharia Informática");
        assertThat(carla).isPositive();
    }

    @Test
    void tipoInativo() {
        long antigo = dados.tipoDocumento(inst, "Antigo", true, false);
        long ana = dados.estudante(inst, curso, "Ana");
        dados.documento(ana, antigo, "VALIDADO", NO_ANO);
        Documentacao d = recolher();
        assertThat(d.tipos()).isEmpty();
        assertThat(de(d, "Ana").documentos()).isEmpty();
    }

    @Test
    void plano() {
        long ana = dados.estudante(inst, curso, "Ana");
        dados.plano(dados.estagio(ana, empresa, null, "EM_CURSO", "2026-11-02", "2027-01-29", NO_ANO), true);
        long bruno = dados.estudante(inst, curso, "Bruno");
        dados.plano(dados.estagio(bruno, empresa, null, "EM_PREPARACAO", "2026-11-02", "2027-01-29", NO_ANO), false);
        long carla = dados.estudante(inst, curso, "Carla");
        dados.estagio(carla, empresa, null, "EM_PREPARACAO", "2026-11-02", "2027-01-29", NO_ANO);
        dados.estudante(inst, curso, "Duarte");

        Documentacao d = recolher();
        assertThat(de(d, "Ana").plano()).isEqualTo("Formalizado");
        assertThat(de(d, "Bruno").plano()).isEqualTo("Por formalizar");
        assertThat(de(d, "Carla").plano()).isEqualTo("Por formalizar");
        assertThat(de(d, "Duarte").plano()).isEqualTo("—");
    }

    @Test
    void relatorioFinal() {
        long ana = dados.estudante(inst, curso, "Ana");
        long a1 = dados.avaliacao(dados.estagio(ana, empresa, null, "CONCLUIDO", "2026-11-02", "2027-01-29", NO_ANO), "EM_CURSO", null, null, null);
        dados.relatorioFinal(a1, ana, false);
        long bruno = dados.estudante(inst, curso, "Bruno");
        long a2 = dados.avaliacao(dados.estagio(bruno, empresa, null, "CONCLUIDO", "2026-11-02", "2027-01-29", NO_ANO), "EM_CURSO", null, null, null);
        dados.relatorioFinal(a2, bruno, true);
        long carla = dados.estudante(inst, curso, "Carla");
        dados.avaliacao(dados.estagio(carla, empresa, null, "CONCLUIDO", "2026-11-02", "2027-01-29", NO_ANO), "EM_CURSO", null, null, null);
        long duarte = dados.estudante(inst, curso, "Duarte");
        dados.estagio(duarte, empresa, null, "EM_CURSO", "2026-11-02", "2027-01-29", NO_ANO);

        Documentacao d = recolher();
        assertThat(de(d, "Ana").relatorio()).isEqualTo("Entregue");
        assertThat(de(d, "Bruno").relatorio()).isEqualTo("Devolvido");
        assertThat(de(d, "Carla").relatorio()).isEqualTo("Em falta");
        assertThat(de(d, "Duarte").relatorio()).isEqualTo("—");
    }

    @Test
    void semAcompanhamentoSemPlano() {
        long ana = dados.estudante(inst, curso, "Ana");
        long s = dados.estagio(ana, empresa, null, "CONCLUIDO", "2026-11-02", "2027-01-29", NO_ANO);
        jdbc.update("update estagio set sem_acompanhamento = true where id = ?", s);
        assertThat(de(recolher(), "Ana").plano()).isEqualTo("—");
    }

    @Test
    void mesmaPopulacaoDoMapa() {
        long ana = dados.estudante(inst, curso, "Ana");
        dados.desativar(ana);
        long outra = dados.instituicao();
        dados.estudante(outra, null, "Alheio");
        assertThat(recolher().linhas()).isEmpty();
    }
}
