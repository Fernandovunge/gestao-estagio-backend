package com.insutec.gestao_estagios.relatorios.repository;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

/**
 * A consulta da Assiduidade e Cumprimento de Horas: os estágios do ano em curso, concluídos ou interrompidos, de estudantes
 * da instituição (e do curso, se o âmbito o tiver), por estudante e data de confirmação.
 */
@Repository
public class RelatorioHorasRepository {

    /**
     * {@code estado}: o do estágio (EM_CURSO, CONCLUIDO, INTERROMPIDO); {@code fechada}: as horas validadas da avaliação
     * fechada (nulas sem ela); {@code plano}: a soma das horas do plano do curso (nula sem plano).
     */
    public record EstagioHoras(long id, String numero, String estudante, String curso, String entidade, String estado, boolean interno,
                               boolean semAcompanhamento, BigDecimal declaradas, BigDecimal fechada, BigDecimal plano) {
    }

    private final JdbcTemplate jdbc;

    public RelatorioHorasRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<EstagioHoras> estagios(Ambito a) {
        return jdbc.query("""
                select s.id, e.numero_estudante, u.nome_completo, c.nome as curso, emp.nome as entidade, s.estado, s.interno,
                       s.sem_acompanhamento, s.horas_declaradas,
                       case when av.estado = 'FECHADA' then av.horas_validadas end as fechada,
                       (select sum(m.horas) from plano_curso p join plano_curso_modulo m on m.plano_id = p.id
                        where p.curso_id = e.curso_id) as plano
                from estagio s
                join estudante e on e.usuario_id = s.estudante_id
                join usuario u on u.id = e.usuario_id
                join empresa emp on emp.id = s.empresa_id
                left join curso c on c.id = e.curso_id
                left join avaliacao av on av.estagio_id = s.id
                where e.instituicao_id = ? and s.confirmado_em >= ? and s.confirmado_em < ?
                  and s.estado in ('EM_CURSO', 'CONCLUIDO', 'INTERROMPIDO') and (?::bigint is null or e.curso_id = ?::bigint)
                order by u.nome_completo, s.confirmado_em
                """, (rs, i) -> new EstagioHoras(rs.getLong("id"), rs.getString("numero_estudante"), rs.getString("nome_completo"),
                rs.getString("curso"), rs.getString("entidade"), rs.getString("estado"), rs.getBoolean("interno"),
                rs.getBoolean("sem_acompanhamento"), rs.getBigDecimal("horas_declaradas"), rs.getBigDecimal("fechada"),
                rs.getBigDecimal("plano")), a.instituicaoId(), a.de(), a.ate(), a.cursoId(), a.cursoId());
    }
}
