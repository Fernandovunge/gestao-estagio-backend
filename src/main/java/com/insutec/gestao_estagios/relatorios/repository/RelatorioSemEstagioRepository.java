package com.insutec.gestao_estagios.relatorios.repository;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/** A consulta dos Estudantes sem Estágio: a situação de cada estudante da instituição (e do curso, se o âmbito o tiver). */
@Repository
public class RelatorioSemEstagioRepository {

    /**
     * {@code candidaturas}: as submetidas no ano letivo; {@code ultima}: candidatura submetida, documento enviado ou pedido
     * externo, o mais recente (nulo sem nenhum).
     */
    public record Situacao(int candidaturas, boolean rejeitados, boolean porValidar, Instant ultima) {
    }

    private final JdbcTemplate jdbc;

    public RelatorioSemEstagioRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Por id do estudante. */
    public Map<Long, Situacao> situacoes(Ambito a) {
        Map<Long, Situacao> situacoes = new HashMap<>();
        jdbc.query("""
                select e.usuario_id,
                       (select count(*) from candidatura c where c.estudante_id = e.usuario_id
                          and c.submetida_em >= ? and c.submetida_em < ?) as candidaturas,
                       exists (select 1 from documento_estudante d where d.estudante_id = e.usuario_id and d.estado = 'REJEITADO') as rejeitados,
                       exists (select 1 from documento_estudante d where d.estudante_id = e.usuario_id and d.estado = 'PENDENTE') as por_validar,
                       greatest((select max(c.submetida_em) from candidatura c where c.estudante_id = e.usuario_id),
                                (select max(d.submetido_em) from documento_estudante d where d.estudante_id = e.usuario_id),
                                (select max(p.criado_em) from pedido_estagio_externo p where p.estudante_id = e.usuario_id)) as ultima
                from estudante e
                where e.instituicao_id = ? and (?::bigint is null or e.curso_id = ?::bigint)
                """, rs -> {
            Timestamp ultima = rs.getTimestamp("ultima");
            situacoes.put(rs.getLong("usuario_id"), new Situacao(rs.getInt("candidaturas"), rs.getBoolean("rejeitados"),
                    rs.getBoolean("por_validar"), ultima == null ? null : ultima.toInstant()));
        }, a.de(), a.ate(), a.instituicaoId(), a.cursoId(), a.cursoId());
        return situacoes;
    }
}
