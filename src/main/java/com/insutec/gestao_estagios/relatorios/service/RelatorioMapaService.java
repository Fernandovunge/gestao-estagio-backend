package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

/**
 * Os dados do Mapa Geral de Estágios: uma linha por estudante da instituição que tem um estágio do ano — confirmado no
 * ano letivo ou, confirmado antes, ainda a decorrer — ou que tem a conta ativa e ainda não foi aprovado em nenhum estágio.
 * O estado vem do mais recente desses estágios.
 */
@Component
public class RelatorioMapaService {

    public static final String EM_BUSCA = "Em busca";
    public static final String A_AGUARDAR = "A aguardar aprovação";

    /** Os estados por esta ordem (também a dos totais). */
    public static final List<String> ESTADOS = List.of(EM_BUSCA, A_AGUARDAR, "Em preparação", "Em curso", "Concluído", "Reprovado",
            "Desistente");

    /** {@code entidade}, {@code orientador}, {@code inicio}, {@code fim} e {@code estagioId} nulos sem estágio no ano. */
    public record LinhaMapa(long estudanteId, String numero, String estudante, String curso, String estado, String entidade,
                            String orientador, LocalDate inicio, LocalDate fim, Long estagioId) {
    }

    private static final String SQL = """
            select e.usuario_id, s.id as estagio_id, e.numero_estudante, u.nome_completo, c.nome as curso, s.estado, s.data_inicio, s.data_fim,
                   emp.nome as entidade, uo.nome_completo as orientador, av.estado as estado_avaliacao, av.resultado,
                   exists (select 1 from pedido_estagio_externo p where p.estudante_id = e.usuario_id and p.estado = 'PENDENTE') as pendente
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
            """;

    private final JdbcTemplate jdbc;

    public RelatorioMapaService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<LinhaMapa> recolher(Ambito a) {
        return jdbc.query(SQL, (rs, i) -> {
            String curso = rs.getString("curso");
            Date inicio = rs.getDate("data_inicio");
            Date fim = rs.getDate("data_fim");
            return new LinhaMapa(rs.getLong("usuario_id"), rs.getString("numero_estudante"), rs.getString("nome_completo"),
                    curso == null ? RelatorioPautaService.SEM_CURSO : curso,
                    estado(rs.getString("estado"), rs.getString("estado_avaliacao"), rs.getString("resultado"), rs.getBoolean("pendente")),
                    rs.getString("entidade"), rs.getString("orientador"),
                    inicio == null ? null : inicio.toLocalDate(), fim == null ? null : fim.toLocalDate(),
                    rs.getObject("estagio_id", Long.class));
        }, a.ate(), a.de(), a.instituicaoId(), a.cursoId(), a.cursoId());
    }

    static String estado(String estagio, String avaliacao, String resultado, boolean pedidoPendente) {
        if (estagio == null) {
            return pedidoPendente ? A_AGUARDAR : EM_BUSCA;
        }
        return switch (estagio) {
            case "EM_PREPARACAO" -> "Em preparação";
            case "EM_CURSO" -> "Em curso";
            case "INTERROMPIDO" -> "Desistente";
            default -> "FECHADA".equals(avaliacao) && "REPROVADO".equals(resultado) ? "Reprovado" : "Concluído";
        };
    }
}
