package com.insutec.gestao_estagios.seguranca.bloqueio;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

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

    /**
     * Bloqueios em curso das contas dadas. A linha guarda o que foi escrito no login
     * (email ou nº de estudante, em minúsculas); se houver os dois, fica o mais tardio.
     */
    public Map<Long, Instant> bloqueiosDasContas(Collection<Long> usuarioIds, Instant agora) {
        Map<Long, Instant> resultado = new HashMap<>();
        if (usuarioIds.isEmpty()) {
            return resultado;
        }
        String marcas = String.join(",", Collections.nCopies(usuarioIds.size(), "?"));
        List<Object> parametros = new ArrayList<>(usuarioIds);
        parametros.addAll(usuarioIds);
        parametros.add(Timestamp.from(agora));
        jdbc.query("""
                select c.usuario_id, max(t.bloqueado_ate) from tentativa_login t
                join (select id as usuario_id, lower(email) as identificador from usuario where id in (%s)
                      union all
                      select usuario_id, lower(numero_estudante) from estudante where usuario_id in (%s)) c
                  on c.identificador = t.identificador
                where t.bloqueado_ate > ?
                group by c.usuario_id
                """.formatted(marcas, marcas),
                rs -> { resultado.put(rs.getLong(1), rs.getTimestamp(2).toInstant()); },
                parametros.toArray());
        return resultado;
    }

    /** Bloqueios em curso, com a conta (pelo email ou pelo nº de estudante) e o último acesso registado. */
    public List<BloqueioAtivo> emCurso(Instant agora) {
        return jdbc.query("""
                select t.identificador, coalesce(u.id, e.usuario_id) as usuario_id,
                       coalesce(u.nome_completo, ue.nome_completo) as nome, t.falhas, t.bloqueado_ate,
                       r.ip, r.navegador
                from tentativa_login t
                left join usuario u on lower(u.email) = t.identificador
                left join estudante e on lower(e.numero_estudante) = t.identificador
                left join usuario ue on ue.id = e.usuario_id
                left join lateral (select ra.ip, ra.navegador from registo_acesso ra
                                   where lower(ra.identificador) = t.identificador
                                   order by ra.criado_em desc limit 1) r on true
                where t.bloqueado_ate > ?
                order by t.bloqueado_ate desc
                """,
                (rs, n) -> new BloqueioAtivo(rs.getString(1), (Long) rs.getObject(2), rs.getString(3), rs.getInt(4),
                        rs.getTimestamp(5).toInstant(), rs.getString(6), rs.getString(7)),
                Timestamp.from(agora));
    }
}
