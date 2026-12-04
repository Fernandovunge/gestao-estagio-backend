package com.insutec.gestao_estagios.relatorios.repository;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

/**
 * As consultas da Pauta Consolidada por Curso: os estágios do ano letivo já terminados (concluídos ou interrompidos), de
 * estudantes da instituição (e do curso, se o âmbito o tiver), por curso (sem curso no fim), estudante e data de confirmação.
 */
@Repository
public class RelatorioPautaRepository {

    /** {@code avaliacaoId} nulo sem avaliação; {@code ficha}: o resultado (1–5) da ficha submetida, nulo sem ela. */
    public record LinhaEstagio(String numero, String estudante, String curso, String entidade, String estadoEstagio, Long avaliacaoId,
                               String estadoAvaliacao, BigDecimal notaFinal, String resultado, BigDecimal horasValidadas,
                               BigDecimal ficha) {
    }

    public record NotaCriterio(long avaliacaoId, String criterio, BigDecimal nota) {
    }

    private final JdbcTemplate jdbc;

    public RelatorioPautaRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<LinhaEstagio> estagiosTerminados(Ambito a) {
        return jdbc.query("""
                select a.id as avaliacao, e.numero_estudante, u.nome_completo, c.nome as curso, emp.nome as entidade,
                       s.estado as estado_estagio, a.estado as estado_avaliacao, a.nota_final, a.resultado, a.horas_validadas,
                       case when f.submetida_em is not null then f.resultado end as ficha
                from estagio s
                join estudante e on e.usuario_id = s.estudante_id
                join usuario u on u.id = e.usuario_id
                join empresa emp on emp.id = s.empresa_id
                left join curso c on c.id = e.curso_id
                left join avaliacao a on a.estagio_id = s.id
                left join ficha_empresa f on f.avaliacao_id = a.id
                where e.instituicao_id = ? and s.confirmado_em >= ? and s.confirmado_em < ?
                  and s.estado in ('CONCLUIDO', 'INTERROMPIDO') and (?::bigint is null or e.curso_id = ?::bigint)
                order by c.nome nulls last, u.nome_completo, s.confirmado_em
                """, (rs, i) -> new LinhaEstagio(rs.getString("numero_estudante"), rs.getString("nome_completo"), rs.getString("curso"),
                rs.getString("entidade"), rs.getString("estado_estagio"), rs.getObject("avaliacao", Long.class),
                rs.getString("estado_avaliacao"), rs.getBigDecimal("nota_final"), rs.getString("resultado"),
                rs.getBigDecimal("horas_validadas"), rs.getBigDecimal("ficha")),
                a.instituicaoId(), a.de(), a.ate(), a.cursoId(), a.cursoId());
    }

    /** As notas a)–g) das avaliações desses estágios. */
    public List<NotaCriterio> criterios(Ambito a) {
        return jdbc.query("""
                select cc.avaliacao_id, cc.criterio, cc.nota
                from classificacao_criterio cc
                join avaliacao a on a.id = cc.avaliacao_id
                join estagio s on s.id = a.estagio_id
                join estudante e on e.usuario_id = s.estudante_id
                where e.instituicao_id = ? and s.confirmado_em >= ? and s.confirmado_em < ?
                  and s.estado in ('CONCLUIDO', 'INTERROMPIDO') and (?::bigint is null or e.curso_id = ?::bigint)
                """, (rs, i) -> new NotaCriterio(rs.getLong(1), rs.getString(2), rs.getBigDecimal(3)),
                a.instituicaoId(), a.de(), a.ate(), a.cursoId(), a.cursoId());
    }
}
