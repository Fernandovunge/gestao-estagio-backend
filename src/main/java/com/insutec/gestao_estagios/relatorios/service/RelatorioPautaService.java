package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;

import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.avaliacao.entity.CriterioRelatorio;
import com.insutec.gestao_estagios.avaliacao.service.NotaFinal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Os dados da Pauta Consolidada por Curso: os estágios do ano letivo já terminados (concluídos ou interrompidos), de
 * estudantes da instituição, com a avaliação. Um bloco por curso, por ordem do nome; "Sem curso" no fim.
 */
@Component
public class RelatorioPautaService {

    public static final String SEM_CURSO = "Sem curso";

    /** {@code ficha} e {@code relatorio} na escala 0–20; {@code nota} só com a avaliação fechada. */
    public record LinhaPauta(String numero, String estudante, String entidade, BigDecimal ficha, BigDecimal relatorio,
                             BigDecimal horas, BigDecimal nota, String resultado, boolean alerta) {

        /** Com a avaliação fechada (Aprovado ou Reprovado). */
        public boolean avaliado() {
            return "Aprovado".equals(resultado) || "Reprovado".equals(resultado);
        }
    }

    public record BlocoCurso(String curso, List<LinhaPauta> linhas) {
    }

    private static final String SQL = """
            select s.id as estagio, a.id as avaliacao, e.numero_estudante, u.nome_completo, c.nome as curso, emp.nome as entidade,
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
            """;

    private final JdbcTemplate jdbc;
    private final AvaliacaoProperties avaliacao;

    public RelatorioPautaService(JdbcTemplate jdbc, AvaliacaoProperties avaliacao) {
        this.jdbc = jdbc;
        this.avaliacao = avaliacao;
    }

    @Transactional(readOnly = true)
    public List<BlocoCurso> recolher(Ambito a) {
        Map<Long, Map<CriterioRelatorio, BigDecimal>> criterios = criterios(a);
        Map<String, List<LinhaPauta>> porCurso = new LinkedHashMap<>();
        jdbc.query(SQL, rs -> {
            String curso = rs.getString("curso");
            long avaliacaoId = rs.getLong("avaliacao");
            boolean temAvaliacao = !rs.wasNull();
            String estadoAvaliacao = rs.getString("estado_avaliacao");
            boolean fechada = "FECHADA".equals(estadoAvaliacao);
            String resultado;
            boolean alerta = false;
            if ("INTERROMPIDO".equals(rs.getString("estado_estagio"))) {
                resultado = "Desistente";
            } else if ("REABERTA".equals(estadoAvaliacao)) {
                resultado = "Em revisão";
            } else if (!fechada) {
                resultado = "Por avaliar";
            } else if ("REPROVADO".equals(rs.getString("resultado"))) {
                resultado = "Reprovado";
                alerta = true;
            } else {
                resultado = "Aprovado";
            }
            BigDecimal ficha = rs.getBigDecimal("ficha");
            Map<CriterioRelatorio, BigDecimal> aG = temAvaliacao ? criterios.get(avaliacaoId) : null;
            BigDecimal relatorio = aG == null || aG.isEmpty() ? null : NotaFinal.calcular(aG, null, avaliacao.getPesos());
            porCurso.computeIfAbsent(curso == null ? SEM_CURSO : curso, k -> new ArrayList<>()).add(new LinhaPauta(
                    rs.getString("numero_estudante"), rs.getString("nome_completo"), rs.getString("entidade"),
                    ficha == null ? null : ficha.multiply(BigDecimal.valueOf(4)).setScale(1),
                    relatorio, rs.getBigDecimal("horas_validadas"),
                    fechada ? rs.getBigDecimal("nota_final") : null, resultado, alerta));
        }, a.instituicaoId(), a.de(), a.ate(), a.cursoId(), a.cursoId());
        return porCurso.entrySet().stream().map(e -> new BlocoCurso(e.getKey(), e.getValue())).toList();
    }

    private Map<Long, Map<CriterioRelatorio, BigDecimal>> criterios(Ambito a) {
        Map<Long, Map<CriterioRelatorio, BigDecimal>> m = new HashMap<>();
        jdbc.query("""
                select cc.avaliacao_id, cc.criterio, cc.nota
                from classificacao_criterio cc
                join avaliacao a on a.id = cc.avaliacao_id
                join estagio s on s.id = a.estagio_id
                join estudante e on e.usuario_id = s.estudante_id
                where e.instituicao_id = ? and s.confirmado_em >= ? and s.confirmado_em < ?
                  and s.estado in ('CONCLUIDO', 'INTERROMPIDO') and (?::bigint is null or e.curso_id = ?::bigint)
                """, rs -> {
            m.computeIfAbsent(rs.getLong(1), k -> new EnumMap<>(CriterioRelatorio.class))
                    .put(CriterioRelatorio.valueOf(rs.getString(2)), rs.getBigDecimal(3));
        }, a.instituicaoId(), a.de(), a.ate(), a.cursoId(), a.cursoId());
        return m;
    }
}
