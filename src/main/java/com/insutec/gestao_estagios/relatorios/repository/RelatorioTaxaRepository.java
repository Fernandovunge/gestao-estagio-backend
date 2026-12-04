package com.insutec.gestao_estagios.relatorios.repository;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.util.List;

/** A consulta da Taxa de Aprovação e Aproveitamento: os anos letivos anteriores ao do âmbito. */
@Repository
public class RelatorioTaxaRepository {

    private final JdbcTemplate jdbc;

    public RelatorioTaxaRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Até {@code quantos} anos letivos da instituição que começaram antes do do âmbito, do mais recente ao mais antigo, com o mesmo curso. */
    public List<Ambito> anosAnteriores(Ambito a, int quantos) {
        return jdbc.query("""
                select id, designacao, inicio, fim from ano_letivo where instituicao_id = ? and inicio < ?
                order by inicio desc limit ?
                """, (rs, i) -> new Ambito(a.instituicaoId(), rs.getLong("id"), rs.getString("designacao"),
                rs.getDate("inicio").toLocalDate(), rs.getDate("fim").toLocalDate(), null, a.cursoId(), a.cursoNome(),
                a.pedidoPor(), a.emitidoEm()), a.instituicaoId(), Date.valueOf(a.inicio()), quantos);
    }
}
