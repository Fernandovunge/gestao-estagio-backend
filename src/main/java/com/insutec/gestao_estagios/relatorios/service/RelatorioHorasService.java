package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;

import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.estagios.dto.AcompanhamentoResponse;
import com.insutec.gestao_estagios.estagios.service.AcompanhamentoService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Os dados da Assiduidade e Cumprimento de Horas: os estágios do ano em curso, concluídos ou interrompidos, com as horas
 * exigidas (80, ou as do plano do curso no interno), as cumpridas e a assiduidade do acompanhamento.
 */
@Component
public class RelatorioHorasService {

    /** O limite do acompanhamento e do relatório da empresa. */
    public static final double ASSIDUIDADE_MINIMA = 85.0;
    public static final String CONCLUIDO = "Concluído";

    /** {@code cumprimento}: cumpridas ÷ exigidas, em % inteiros. {@code assiduidade}: null sem acompanhamento. */
    public record LinhaHoras(String numero, String estudante, String curso, String entidade, String estado, BigDecimal exigidas,
                             BigDecimal cumpridas, int cumprimento, Double assiduidade) {

        public boolean alertaCumprimento() {
            return CONCLUIDO.equals(estado) && cumprimento < 100;
        }

        public boolean alertaAssiduidade() {
            return assiduidade != null && assiduidade < ASSIDUIDADE_MINIMA;
        }
    }

    private record Base(long id, String numero, String estudante, String curso, String entidade, String estado, boolean interno,
                        boolean semAcompanhamento, BigDecimal declaradas, BigDecimal fechada, BigDecimal plano) {
    }

    private final JdbcTemplate jdbc;
    private final AcompanhamentoService acompanhamento;
    private final AvaliacaoProperties avaliacao;

    public RelatorioHorasService(JdbcTemplate jdbc, AcompanhamentoService acompanhamento, AvaliacaoProperties avaliacao) {
        this.jdbc = jdbc;
        this.acompanhamento = acompanhamento;
        this.avaliacao = avaliacao;
    }

    @Transactional(readOnly = true)
    public List<LinhaHoras> recolher(Ambito a) {
        List<Base> base = jdbc.query("""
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
                """, (rs, i) -> new Base(rs.getLong("id"), rs.getString("numero_estudante"), rs.getString("nome_completo"),
                rs.getString("curso"), rs.getString("entidade"), estado(rs.getString("estado")), rs.getBoolean("interno"),
                rs.getBoolean("sem_acompanhamento"), rs.getBigDecimal("horas_declaradas"), rs.getBigDecimal("fechada"),
                rs.getBigDecimal("plano")), a.instituicaoId(), a.de(), a.ate(), a.cursoId(), a.cursoId());

        Map<Long, AcompanhamentoResponse> porId = acompanhamento.dosEstagios(base.stream().map(Base::id).toList()).stream()
                .collect(Collectors.toMap(AcompanhamentoResponse::estagioId, Function.identity()));
        BigDecimal minimas = BigDecimal.valueOf(avaliacao.getHorasMinimas());
        List<LinhaHoras> linhas = new ArrayList<>();
        for (Base b : base) {
            AcompanhamentoResponse r = porId.get(b.id());
            BigDecimal exigidas = b.interno() && b.plano() != null && b.plano().compareTo(minimas) > 0 ? b.plano() : minimas;
            BigDecimal cumpridas;
            if (b.fechada() != null) {
                cumpridas = b.fechada();
            } else if (b.semAcompanhamento()) {
                cumpridas = b.declaradas() == null ? BigDecimal.ZERO : b.declaradas();
            } else {
                cumpridas = r == null || r.horasValidadas() == null ? BigDecimal.ZERO : r.horasValidadas();
            }
            int cumprimento = cumpridas.multiply(BigDecimal.valueOf(100)).divide(exigidas, 0, RoundingMode.HALF_UP).intValue();
            Double assiduidade = b.semAcompanhamento() || r == null ? null : r.assiduidade();
            linhas.add(new LinhaHoras(b.numero(), b.estudante(), b.curso() == null ? RelatorioPautaService.SEM_CURSO : b.curso(), b.entidade(),
                    b.estado(), exigidas, cumpridas, cumprimento, assiduidade));
        }
        return linhas;
    }

    private static String estado(String e) {
        return switch (e) {
            case "EM_CURSO" -> "Em curso";
            case "CONCLUIDO" -> CONCLUIDO;
            default -> "Interrompido";
        };
    }
}
