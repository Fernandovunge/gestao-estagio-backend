package com.insutec.gestao_estagios.relatorios.repository;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** As consultas da Declaração de Orientação. */
@Repository
public class DeclaracaoOrientacaoRepository {

    /** {@code curso} e {@code fim} podem ser nulos. */
    public record EstagioOrientado(String estudante, String curso, String entidade, LocalDate inicio, LocalDate fim, BigDecimal nota) {
    }

    private final JdbcTemplate jdbc;

    public DeclaracaoOrientacaoRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** O nome do orientador, se for da instituição. */
    public Optional<String> nomeOrientador(long orientadorId, long instituicaoId) {
        return jdbc.queryForList("""
                select u.nome_completo from orientador o join usuario u on u.id = o.usuario_id
                where o.usuario_id = ? and u.instituicao_id = ?
                """, String.class, orientadorId, instituicaoId).stream().findFirst();
    }

    /** Os estágios do ano letivo que orientou, concluídos e com a avaliação fechada, por estudante e data de confirmação. */
    public List<EstagioOrientado> estagiosConcluidos(long orientadorId, Ambito a) {
        return jdbc.query("""
                select u.nome_completo, c.nome as curso, emp.nome as entidade, coalesce(s.inicio_efetivo, s.data_inicio) as inicio,
                       s.data_fim, av.nota_final
                from estagio s
                join estudante e on e.usuario_id = s.estudante_id
                join usuario u on u.id = e.usuario_id
                join empresa emp on emp.id = s.empresa_id
                join avaliacao av on av.estagio_id = s.id
                left join curso c on c.id = e.curso_id
                where s.orientador_id = ? and e.instituicao_id = ? and s.confirmado_em >= ? and s.confirmado_em < ?
                  and s.estado = 'CONCLUIDO' and av.estado = 'FECHADA'
                order by u.nome_completo, s.confirmado_em
                """, (rs, i) -> {
            Date fim = rs.getDate("data_fim");
            return new EstagioOrientado(rs.getString("nome_completo"), rs.getString("curso"), rs.getString("entidade"),
                    rs.getDate("inicio").toLocalDate(), fim == null ? null : fim.toLocalDate(), rs.getBigDecimal("nota_final"));
        }, orientadorId, a.instituicaoId(), a.de(), a.ate());
    }
}
