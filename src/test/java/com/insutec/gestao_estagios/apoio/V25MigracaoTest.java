package com.insutec.gestao_estagios.apoio;

import com.insutec.gestao_estagios.estagios.DadosPlano;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V25: estágio externo já concluído; os pedidos antigos ficam como estavam (spec 2026-11-21). */
class V25MigracaoTest {

    private static final String BASE = "gestao_estagios_it_v25";

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    private static Flyway flyway(String url, String alvo) {
        return Flyway.configure().dataSource(url, BaseTemporaria.utilizador(), BaseTemporaria.senha())
                .locations("classpath:db/migration").target(alvo).load();
    }

    private static long ficheiro(JdbcTemplate jdbc, long dono, String caminho) {
        return jdbc.queryForObject("""
                insert into ficheiro (nome_original, tipo_conteudo, tamanho_bytes, hash_sha256, caminho_relativo, dono_usuario_id)
                values ('x.pdf', 'application/pdf', 10, 'h', ?, ?) returning id""", Long.class, caminho, dono);
    }

    @Test
    void pedidoAntigoFicaNaoConcluidoEIntactoECheckRecusaConcluidoSemRelatorio() {
        String url = BaseTemporaria.criar(BASE);
        flyway(url, "24").migrate();
        JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(url, BaseTemporaria.utilizador(), BaseTemporaria.senha()));
        DadosPlano d = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-30");
        long f = ficheiro(jdbc, d.estudante, "externos/a.pdf");
        long pedido = jdbc.queryForObject("""
                insert into pedido_estagio_externo (estudante_id, empresa_nome, empresa_nif, empresa_contacto, data_inicio, data_fim,
                  modalidade, dias_trabalho, hora_entrada, hora_saida, pausa_minutos, comprovativo_ficheiro_id, estado, criado_em)
                values (?, 'Fam', '5000123456', 'a@b.ao', '2027-02-01', '2027-04-30', 'REMOTO', 'MONDAY', '09:00', '17:00', 60, ?,
                  'REJEITADO', now()) returning id""", Long.class, d.estudante, f);

        flyway(url, "latest").migrate();

        assertThat(jdbc.queryForObject("select concluido from pedido_estagio_externo where id = ?", Boolean.class, pedido)).isFalse();
        assertThat(jdbc.queryForObject("select hora_entrada::text from pedido_estagio_externo where id = ?", String.class, pedido))
                .isEqualTo("09:00:00");
        assertThat(jdbc.queryForObject("select sem_acompanhamento from estagio where id = ?", Boolean.class, d.estagio)).isFalse();
        for (String coluna : new String[]{"pedido_estagio_externo.horas_totais", "pedido_estagio_externo.relatorio_ficheiro_id",
                "estagio.horas_declaradas", "relatorio_estagio.devolvido_em", "relatorio_estagio.motivo_devolucao"}) {
            String[] p = coluna.split("\\.");
            assertThat(jdbc.queryForObject("select count(*) from information_schema.columns where table_name = ? and column_name = ?",
                    Long.class, p[0], p[1])).as(coluna).isEqualTo(1L);
        }

        assertThatThrownBy(() -> jdbc.update("""
                insert into pedido_estagio_externo (estudante_id, empresa_nome, empresa_nif, empresa_contacto, data_inicio, data_fim,
                  concluido, horas_totais, comprovativo_ficheiro_id, estado, criado_em)
                values (?, 'Fam', '5000123456', 'a@b.ao', '2026-02-01', '2026-04-30', true, 120, ?, 'CANCELADO', now())""",
                d.estudante, f)).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_pedido_externo_concluido");
        assertThatThrownBy(() -> jdbc.update("""
                insert into pedido_estagio_externo (estudante_id, empresa_nome, empresa_nif, empresa_contacto, data_inicio, data_fim,
                  comprovativo_ficheiro_id, estado, criado_em)
                values (?, 'Fam', '5000123456', 'a@b.ao', '2026-02-01', '2026-04-30', ?, 'CANCELADO', now())""",
                d.estudante, f)).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_pedido_externo_concluido");
        long r = ficheiro(jdbc, d.estudante, "externos/r.pdf");
        jdbc.update("""
                insert into pedido_estagio_externo (estudante_id, empresa_nome, empresa_nif, empresa_contacto, data_inicio, data_fim,
                  concluido, horas_totais, relatorio_ficheiro_id, comprovativo_ficheiro_id, estado, criado_em)
                values (?, 'Fam', '5000123456', 'a@b.ao', '2026-02-01', '2026-04-30', true, 120, ?, ?, 'CANCELADO', now())""",
                d.estudante, r, f);
    }
}
