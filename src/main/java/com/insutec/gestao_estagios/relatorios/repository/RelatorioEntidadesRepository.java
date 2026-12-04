package com.insutec.gestao_estagios.relatorios.repository;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * A consulta das Entidades Acolhedoras: as entidades com vagas publicadas no ano letivo (para os cursos da instituição, ou
 * sem cursos-alvo) ou com estágios do ano de estudantes da instituição, das com mais estágios para as com menos.
 */
@Repository
public class RelatorioEntidadesRepository {

    /** {@code semVagas}: entidade externa ou a interna, que não publicam vagas. */
    public record Entidade(String nome, String setor, boolean semVagas, int vagas, int lugares, int estagios, int emCurso,
                           int concluidos) {
    }

    private final JdbcTemplate jdbc;

    public RelatorioEntidadesRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Entidade> entidades(Ambito a) {
        return jdbc.query("""
                with vagas_ano as (
                    select v.empresa_id, count(*) as vagas, sum(v.numero_vagas) as lugares
                    from vaga v
                    where v.data_publicacao >= ? and v.data_publicacao < ? and v.estado <> 'RASCUNHO'
                      and (not exists (select 1 from vaga_curso_alvo x where x.vaga_id = v.id)
                           or exists (select 1 from vaga_curso_alvo x join curso c on c.id = x.curso_id
                                      where x.vaga_id = v.id and c.instituicao_id = ? and (?::bigint is null or x.curso_id = ?::bigint)))
                    group by v.empresa_id
                ), estagios_ano as (
                    select s.empresa_id, count(*) as estagios,
                           count(*) filter (where s.estado = 'EM_CURSO') as em_curso,
                           count(*) filter (where s.estado = 'CONCLUIDO') as concluidos
                    from estagio s
                    join estudante e on e.usuario_id = s.estudante_id
                    where e.instituicao_id = ? and s.confirmado_em >= ? and s.confirmado_em < ?
                      and (?::bigint is null or e.curso_id = ?::bigint)
                    group by s.empresa_id
                )
                select emp.nome, emp.setor_atividade, emp.estado_aprovacao in ('EXTERNA', 'INTERNA') as sem_vagas,
                       coalesce(va.vagas, 0) as vagas, coalesce(va.lugares, 0) as lugares, coalesce(ea.estagios, 0) as estagios,
                       coalesce(ea.em_curso, 0) as em_curso, coalesce(ea.concluidos, 0) as concluidos
                from empresa emp
                left join vagas_ano va on va.empresa_id = emp.id
                left join estagios_ano ea on ea.empresa_id = emp.id
                where va.empresa_id is not null or ea.empresa_id is not null
                order by coalesce(ea.estagios, 0) desc, emp.nome
                """, (rs, i) -> new Entidade(rs.getString("nome"), rs.getString("setor_atividade"), rs.getBoolean("sem_vagas"),
                rs.getInt("vagas"), rs.getInt("lugares"), rs.getInt("estagios"), rs.getInt("em_curso"), rs.getInt("concluidos")),
                a.de(), a.ate(), a.instituicaoId(), a.cursoId(), a.cursoId(),
                a.instituicaoId(), a.de(), a.ate(), a.cursoId(), a.cursoId());
    }
}
