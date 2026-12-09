package com.insutec.gestao_estagios.estagios;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.insutec.gestao_estagios.estagios.dto.RegistoRequest;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V19: o plano de atividades substitui as tarefas. */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
class PlanoAtividadesEsquemaIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_plano_esquema";

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private JdbcTemplate jdbc;
    @Autowired private ObjectMapper json;

    private boolean existe(String tabela) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select exists (select 1 from information_schema.tables where table_name = ?)", Boolean.class, tabela));
    }

    @Test
    void tabelasDasTarefasSaem() {
        assertThat(List.of("tarefa", "tarefa_historico", "registo_tarefa")).noneMatch(this::existe);
    }

    @Test
    void v22RetiraADescricaoDoPlanoBase() {
        assertThat(jdbc.queryForObject("select count(*) from information_schema.columns where table_name = 'plano_modelo' "
                + "and column_name = 'descricao'", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from information_schema.columns where table_name = 'plano_modelo_atividade' "
                + "and column_name = 'descricao'", Integer.class)).isEqualTo(1);
    }

    @Test
    void tabelasDoPlanoExistem() {
        assertThat(List.of("plano_modelo", "plano_modelo_atividade", "atividade", "atividade_submissao",
                "atividade_anexo", "atividade_historico")).allMatch(this::existe);
    }

    @Test
    void estadosLimitadosPorCheck() {
        String defs = String.join(" ", jdbc.queryForList("""
                select pg_get_constraintdef(c.oid) from pg_constraint c join pg_class t on t.oid = c.conrelid
                where t.relname in ('atividade', 'atividade_submissao') and c.contype = 'c'""", String.class));

        assertThat(defs).contains("POR_SUBMETER", "NAO_ENTREGUE", "VALIDADA", "REJEITADA").doesNotContain("CONFORME");
    }

    @Test
    void registoComTarefaIdsAntigosERecusado() {
        // Desde 2026-11-20 um campo que já não existe é recusado (fail-on-unknown-properties), em vez de ignorado.
        assertThatThrownBy(() -> json.readValue("""
                {"data":"2026-11-10","atividades":"Implementei o ecrã de login.","horas":7.5,"tarefaIds":[7]}""",
                RegistoRequest.class)).isInstanceOf(tools.jackson.databind.exc.UnrecognizedPropertyException.class);
    }

    private boolean coluna(String tabela, String coluna) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                select exists (select 1 from information_schema.columns where table_name = ? and column_name = ?)""",
                Boolean.class, tabela, coluna));
    }

    /** V21: plano ajustado ao documento de estruturação (spec 2026-11-16). */
    @Test
    void v21CriaTabelasEColunas() {
        assertThat(List.of("plano_modelo_objetivo", "plano_modelo_curso", "plano_modelo_competencia", "plano_modelo_fase",
                "plano_modelo_atividade_competencia", "plano_estagio", "plano_estagio_objetivo", "plano_estagio_competencia",
                "plano_estagio_historico", "atividade_fase", "atividade_competencia", "atividade_tarefa")).allMatch(this::existe);
        assertThat(List.of("departamento", "regime", "objetivo_geral")).allMatch(c -> coluna("plano_modelo", c));
        assertThat(List.of("fase_id", "codigo", "orientacoes", "dia_inicio", "resultado_esperado",
                "criterio_conclusao", "evidencia")).allMatch(c -> coluna("plano_modelo_atividade", c));
        assertThat(List.of("fase_id", "codigo", "orientacoes", "data_inicio_prevista", "responsavel",
                "resultado_esperado", "criterio_conclusao", "evidencia", "iniciada_em", "concluida_em"))
                .allMatch(c -> coluna("atividade", c));
        assertThat(List.of("modelo_origem_id", "formalizado_em")).allMatch(c -> coluna("plano_estagio", c));
        assertThat(coluna("vaga", "plano_modelo_id")).isTrue();
    }

    /**
     * V32 (2026-12-09): o objetivo de cada atividade não servia para nada e saiu; o responsável sai do Plano Base
     * (um modelo não sabe quem vai acompanhar) mas fica na atividade do estágio, onde o supervisor o define.
     */
    @Test
    void v32TiraObjetivoDasAtividadesEResponsavelDoPlanoBase() {
        assertThat(coluna("plano_modelo_atividade", "objetivo")).isFalse();
        assertThat(coluna("plano_modelo_atividade", "responsavel")).isFalse();
        assertThat(coluna("atividade", "objetivo")).isFalse();
        assertThat(coluna("atividade", "responsavel")).isTrue();
    }

    @Test
    void v21EstadosEDecisoesNovos() {
        String defs = String.join(" ", jdbc.queryForList("""
                select pg_get_constraintdef(c.oid) from pg_constraint c join pg_class t on t.oid = c.conrelid
                where t.relname in ('atividade', 'atividade_submissao') and c.contype = 'c'""", String.class));

        assertThat(defs).contains("EM_EXECUCAO", "EM_CORRECAO", "CORRECAO");
    }
}
