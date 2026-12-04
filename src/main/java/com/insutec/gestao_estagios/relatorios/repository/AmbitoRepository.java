package com.insutec.gestao_estagios.relatorios.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.time.LocalDate;
import java.util.Optional;

/** As consultas do âmbito dos relatórios: o curso (da instituição) e o início da etapa de Preparação do ano letivo. */
@Repository
public class AmbitoRepository {

    private final JdbcTemplate jdbc;

    public AmbitoRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<String> nomeCurso(long cursoId, long instituicaoId) {
        return jdbc.queryForList("select nome from curso where id = ? and instituicao_id = ?", String.class, cursoId, instituicaoId)
                .stream().findFirst();
    }

    /** Nulo se o ano letivo não tiver a etapa. */
    public LocalDate inicioPreparacao(long anoLetivoId) {
        return jdbc.query("select inicio from etapa_ano_letivo where ano_letivo_id = ? and tipo = 'PREPARACAO'",
                rs -> rs.next() ? rs.getObject(1, Date.class).toLocalDate() : null, anoLetivoId);
    }
}
