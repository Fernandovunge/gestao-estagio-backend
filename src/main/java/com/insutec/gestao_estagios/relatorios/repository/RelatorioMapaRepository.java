package com.insutec.gestao_estagios.relatorios.repository;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

/**
 * A consulta do Mapa Geral de Estágios: os estudantes da instituição (e do curso, se o âmbito o tiver) com um estágio do
 * ano — confirmado no ano letivo ou, confirmado antes, ainda a decorrer — ou com a conta ativa e ainda sem aprovação em
 * nenhum estágio; de cada um, o mais recente desses estágios. O pedido externo pendente é o que estava por decidir no
 * fim do ano letivo (criado antes e decidido depois, ou ainda por decidir), para um ano passado sair como era.
 */
@Repository
public class RelatorioMapaRepository {

    /** Os campos do estágio ({@code estagioId}, {@code estado}, datas, entidade, orientador, avaliação) nulos sem estágio no ano. */
    public record LinhaEstudante(long estudanteId, Long estagioId, String numero, String estudante, String curso, String estado,
                                 LocalDate inicio, LocalDate fim, String entidade, String orientador, String estadoAvaliacao,
                                 String resultado, boolean pedidoPendente) {
    }

    private final JdbcTemplate jdbc;

    public RelatorioMapaRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<LinhaEstudante> estudantes(Ambito a) {
        return jdbc.query("""
                select e.usuario_id, s.id as estagio_id, e.numero_estudante, u.nome_completo, c.nome as curso, s.estado, s.data_inicio, s.data_fim,
                       emp.nome as entidade, uo.nome_completo as orientador, av.estado as estado_avaliacao, av.resultado,
                       exists (select 1 from pedido_estagio_externo p where p.estudante_id = e.usuario_id and p.criado_em < ?
                                   and (p.estado = 'PENDENTE' or p.decidido_em >= ?)) as pendente
                from estudante e
                join usuario u on u.id = e.usuario_id
                left join curso c on c.id = e.curso_id
                left join lateral (select x.* from estagio x where x.estudante_id = e.usuario_id
                                     and x.confirmado_em < ? and (x.confirmado_em >= ? or x.estado in ('EM_PREPARACAO', 'EM_CURSO'))
                                   order by x.confirmado_em desc, x.id desc limit 1) s on true
                left join empresa emp on emp.id = s.empresa_id
                left join usuario uo on uo.id = s.orientador_id
                left join avaliacao av on av.estagio_id = s.id
                where e.instituicao_id = ? and (?::bigint is null or e.curso_id = ?::bigint)
                  and (s.id is not null or (u.conta_ativa and not exists (
                        select 1 from estagio x join avaliacao ax on ax.estagio_id = x.id
                        where x.estudante_id = e.usuario_id and ax.estado = 'FECHADA' and ax.resultado = 'APROVADO')))
                order by c.nome nulls last, u.nome_completo, e.usuario_id
                """, (rs, i) -> {
            Date inicio = rs.getDate("data_inicio");
            Date fim = rs.getDate("data_fim");
            return new LinhaEstudante(rs.getLong("usuario_id"), rs.getObject("estagio_id", Long.class), rs.getString("numero_estudante"),
                    rs.getString("nome_completo"), rs.getString("curso"), rs.getString("estado"),
                    inicio == null ? null : inicio.toLocalDate(), fim == null ? null : fim.toLocalDate(), rs.getString("entidade"),
                    rs.getString("orientador"), rs.getString("estado_avaliacao"), rs.getString("resultado"), rs.getBoolean("pendente"));
        }, a.ate(), a.ate(), a.ate(), a.de(), a.instituicaoId(), a.cursoId(), a.cursoId());
    }
}
