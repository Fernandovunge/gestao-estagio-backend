package com.insutec.gestao_estagios.seguranca.bloqueio;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

/** Acesso à tabela tentativa_login (uma linha por identificador escrito). */
@Repository
public class RepositorioTentativas {

    private final JdbcTemplate jdbc;

    public RepositorioTentativas(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Instant> bloqueadoAte(String identificador) {
        return jdbc.query(
                "select bloqueado_ate from tentativa_login where identificador = ?",
                (rs, i) -> Optional.ofNullable(rs.getTimestamp(1)).map(Timestamp::toInstant),
                identificador
        ).stream().findFirst().flatMap(o -> o);
    }

    /**
     * Soma uma falha numa só instrução (pedidos simultâneos não se perdem)
     * e devolve o total. Se a última falha for anterior a recomecarAntesDe,
     * a contagem volta a 1.
     */
    public int registarFalha(String identificador, Instant agora, Instant recomecarAntesDe) {
        Integer falhas = jdbc.queryForObject("""
                insert into tentativa_login (identificador, falhas, ultima_falha) values (?, 1, ?)
                on conflict (identificador) do update set
                  falhas = case when tentativa_login.ultima_falha < ? then 1
                                else tentativa_login.falhas + 1 end,
                  ultima_falha = excluded.ultima_falha
                returning falhas
                """, Integer.class,
                identificador, Timestamp.from(agora), Timestamp.from(recomecarAntesDe));
        return falhas == null ? 0 : falhas;
    }

    /** Ativa o bloqueio e recomeça a contagem. */
    public void bloquear(String identificador, Instant ate) {
        jdbc.update("update tentativa_login set bloqueado_ate = ?, falhas = 0 where identificador = ?",
                Timestamp.from(ate), identificador);
    }

    public void apagar(String identificador) {
        jdbc.update("delete from tentativa_login where identificador = ?", identificador);
    }

    /**
     * Apaga as linhas que já não têm efeito: última falha anterior a
     * falhasAntesDe (a contagem recomeçaria) e sem bloqueio em curso.
     */
    public int apagarSemEfeito(Instant falhasAntesDe, Instant agora) {
        return jdbc.update("""
                delete from tentativa_login
                where ultima_falha < ? and (bloqueado_ate is null or bloqueado_ate <= ?)
                """, Timestamp.from(falhasAntesDe), Timestamp.from(agora));
    }

    /** Apaga as chaves do email e do nº de estudante desta conta. */
    public void apagarDaConta(Long usuarioId) {
        jdbc.update("""
                delete from tentativa_login where identificador in (
                  select lower(email) from usuario where id = ?
                  union
                  select lower(numero_estudante) from estudante where usuario_id = ?)
                """, usuarioId, usuarioId);
    }
}
