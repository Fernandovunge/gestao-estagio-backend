package com.insutec.gestao_estagios.documentos;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.documentos.service.FaseEstudante;
import com.insutec.gestao_estagios.documentos.service.FaseEstudante.Fase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/** A fase do estudante vem dos seus estágios; a mesma regra em Java e em SQL. */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
@Transactional
class FaseEstudanteIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_fase_estudante";

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private FaseEstudante fase;
    @Autowired private JdbcTemplate jdbc;
    private int seq;

    private long estudante(String... estadosDosEstagios) {
        int n = ++seq;
        long inst = jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
        long id = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, instituicao_id, criado_em, atualizado_em)
                values (?, ?, 'hash', true, true, false, ?, now(), now()) returning id""", Long.class, "E" + n, "fase" + n + "@x.ao", inst);
        jdbc.update("insert into estudante (usuario_id, numero_estudante, instituicao_id) values (?, ?, ?)", id, "F" + id, inst);
        long empresa = jdbc.queryForObject("""
                insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa, criado_em, atualizado_em)
                values (?, ?, 'e@x.ao', 'EXTERNA', false, now(), now()) returning id""", Long.class, "Emp" + id, "N" + id);
        for (String estado : estadosDosEstagios) {
            jdbc.update("""
                    insert into estagio (estudante_id, empresa_id, externo, estado, confirmado_em, criado_em, atualizado_em)
                    values (?, ?, true, ?, now(), now(), now())""", id, empresa, estado);
        }
        return id;
    }

    private Fase emSql(long estudante) {
        return Fase.valueOf(jdbc.queryForObject("select " + FaseEstudante.SQL_FASE + " from estudante e where e.usuario_id = ?",
                String.class, estudante));
    }

    private void confere(Fase esperada, String... estados) {
        long e = estudante(estados);
        assertThat(fase.de(e)).isEqualTo(esperada);
        assertThat(emSql(e)).isEqualTo(esperada);
    }

    @Test
    void semEstagio() {
        confere(Fase.SEM_ESTAGIO);
    }

    @Test
    void porEstado() {
        confere(Fase.PREPARACAO, "EM_PREPARACAO");
        confere(Fase.CURSO, "EM_CURSO");
        confere(Fase.CONCLUIDO, "CONCLUIDO");
    }

    @Test
    void interrompidoContaComoSemEstagio() {
        confere(Fase.SEM_ESTAGIO, "INTERROMPIDO");
    }

    @Test
    void precedenciaComVariosEstagios() {
        // Desde a V28 só um estágio não interrompido por estudante: os outros são interrompidos.
        confere(Fase.PREPARACAO, "INTERROMPIDO", "EM_PREPARACAO");
        confere(Fase.CURSO, "INTERROMPIDO", "EM_CURSO");
        confere(Fase.CONCLUIDO, "INTERROMPIDO", "INTERROMPIDO", "CONCLUIDO");
    }

    @Test
    void tiposExistentesFicamParaTodos() {
        long inst = jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
        jdbc.update("insert into tipo_documento (instituicao_id, nome, obrigatorio, ativo, criado_em, atualizado_em) values (?, 'X', true, true, now(), now())", inst);
        assertThat(jdbc.queryForObject("select aplica_a from tipo_documento where nome = 'X'", String.class)).isEqualTo("TODOS");
    }
}
