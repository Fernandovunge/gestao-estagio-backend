package com.insutec.gestao_estagios.cartas.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** O número seguinte das cartas de um ano, de forma atómica (uma linha por ano em carta_numeracao). */
@Repository
public class CartaNumeracaoRepository {

    private final JdbcTemplate jdbc;

    public CartaNumeracaoRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public int proximo(int ano) {
        Integer n = jdbc.queryForObject("""
                insert into carta_numeracao (ano, ultimo) values (?, 1)
                on conflict (ano) do update set ultimo = carta_numeracao.ultimo + 1
                returning ultimo
                """, Integer.class, ano);
        return n == null ? 1 : n;
    }
}
