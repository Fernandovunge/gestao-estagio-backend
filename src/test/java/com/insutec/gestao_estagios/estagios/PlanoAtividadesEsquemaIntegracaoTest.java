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
    void registoAceitaTarefaIdsAntigosEIgnora() {
        RegistoRequest r = json.readValue("""
                {"data":"2026-11-10","atividades":"Implementei o ecrã de login.","horas":7.5,"tarefaIds":[7]}""",
                RegistoRequest.class);

        assertThat(r.atividades()).isEqualTo("Implementei o ecrã de login.");
    }
}
