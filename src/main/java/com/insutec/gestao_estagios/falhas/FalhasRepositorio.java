package com.insutec.gestao_estagios.falhas;

import com.insutec.gestao_estagios.falhas.dto.FalhaResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Acesso à tabela falha_sistema (V20). */
@Repository
public class FalhasRepositorio {

    private static final String COLUNAS = """
            select f.id, f.tipo, f.descricao, f.mensagem, f.ocorrencias, f.primeira_em, f.ultima_em,
                   f.resolvida_em, u.nome_completo as resolvida_por
            from falha_sistema f left join usuario u on u.id = f.resolvida_por_id
            """;

    private static final RowMapper<FalhaResponse> LINHA = (rs, n) -> new FalhaResponse(
            rs.getLong("id"), rs.getString("tipo"), rs.getString("descricao"), rs.getString("mensagem"),
            rs.getInt("ocorrencias"), instante(rs.getTimestamp("primeira_em")), instante(rs.getTimestamp("ultima_em")),
            instante(rs.getTimestamp("resolvida_em")), rs.getString("resolvida_por"));

    private final JdbcTemplate jdbc;

    public FalhasRepositorio(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Abre a falha ou sobe o contador da que está em aberto; devolve true se a linha é nova. */
    public boolean registar(TipoFalha tipo, String chave, String descricao, String mensagem, Instant agora) {
        Timestamp t = Timestamp.from(agora);
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                INSERT INTO falha_sistema (tipo, chave, descricao, mensagem, ocorrencias, primeira_em, ultima_em)
                VALUES (?, ?, ?, ?, 1, ?, ?)
                ON CONFLICT (tipo, chave) WHERE resolvida_em IS NULL
                DO UPDATE SET ocorrencias = falha_sistema.ocorrencias + 1, ultima_em = EXCLUDED.ultima_em,
                              mensagem = EXCLUDED.mensagem, descricao = EXCLUDED.descricao
                RETURNING (xmax = 0) AS nova
                """, Boolean.class, tipo.name(), chave, descricao, mensagem, t, t));
    }

    public int resolverAberta(TipoFalha tipo, String chave, Instant agora) {
        return jdbc.update("update falha_sistema set resolvida_em = ? where tipo = ? and chave = ? and resolvida_em is null",
                Timestamp.from(agora), tipo.name(), chave);
    }

    /** Resolve se estiver em aberto: 1 resolvida, 0 já estava resolvida ou não existe. */
    public int resolver(long id, long adminId, Instant agora) {
        return jdbc.update("update falha_sistema set resolvida_em = ?, resolvida_por_id = ? where id = ? and resolvida_em is null",
                Timestamp.from(agora), adminId, id);
    }

    public boolean existe(long id) {
        return Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from falha_sistema where id = ?)",
                Boolean.class, id));
    }

    public List<FalhaResponse> abertas() {
        return jdbc.query(COLUNAS + " where f.resolvida_em is null order by f.ultima_em desc, f.id desc", LINHA);
    }

    public List<FalhaResponse> resolvidasDesde(Instant limite) {
        return jdbc.query(COLUNAS + " where f.resolvida_em >= ? order by f.resolvida_em desc, f.id desc", LINHA,
                Timestamp.from(limite));
    }

    public long contarAbertas() {
        Long n = jdbc.queryForObject("select count(*) from falha_sistema where resolvida_em is null", Long.class);
        return n == null ? 0 : n;
    }

    public int apagarResolvidasAntesDe(Instant limite) {
        return jdbc.update("delete from falha_sistema where resolvida_em < ?", Timestamp.from(limite));
    }

    private static Instant instante(Timestamp t) {
        return Optional.ofNullable(t).map(Timestamp::toInstant).orElse(null);
    }
}
