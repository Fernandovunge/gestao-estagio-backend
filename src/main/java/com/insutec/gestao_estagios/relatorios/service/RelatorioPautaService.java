package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;

import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.avaliacao.entity.CriterioRelatorio;
import com.insutec.gestao_estagios.avaliacao.service.NotaFinal;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioPautaRepository;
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
 * Monta a Pauta Consolidada por Curso (consultas no {@link RelatorioPautaRepository}): os estágios do ano letivo já terminados (concluídos ou interrompidos), de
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

    private final RelatorioPautaRepository repositorio;
    private final AvaliacaoProperties avaliacao;

    public RelatorioPautaService(RelatorioPautaRepository repositorio, AvaliacaoProperties avaliacao) {
        this.repositorio = repositorio;
        this.avaliacao = avaliacao;
    }

    @Transactional(readOnly = true)
    public List<BlocoCurso> recolher(Ambito a) {
        Map<Long, Map<CriterioRelatorio, BigDecimal>> criterios = new HashMap<>();
        for (var n : repositorio.criterios(a)) {
            criterios.computeIfAbsent(n.avaliacaoId(), k -> new EnumMap<>(CriterioRelatorio.class))
                    .put(CriterioRelatorio.valueOf(n.criterio()), n.nota());
        }
        Map<String, List<LinhaPauta>> porCurso = new LinkedHashMap<>();
        for (var l : repositorio.estagiosTerminados(a)) {
            boolean fechada = "FECHADA".equals(l.estadoAvaliacao());
            String resultado;
            boolean alerta = false;
            if ("INTERROMPIDO".equals(l.estadoEstagio())) {
                resultado = "Desistente";
            } else if ("REABERTA".equals(l.estadoAvaliacao())) {
                resultado = "Em revisão";
            } else if (!fechada) {
                resultado = "Por avaliar";
            } else if ("REPROVADO".equals(l.resultado())) {
                resultado = "Reprovado";
                alerta = true;
            } else {
                resultado = "Aprovado";
            }
            Map<CriterioRelatorio, BigDecimal> aG = l.avaliacaoId() == null ? null : criterios.get(l.avaliacaoId());
            BigDecimal relatorio = aG == null || aG.isEmpty() ? null : NotaFinal.calcular(aG, null, avaliacao.getPesos());
            porCurso.computeIfAbsent(l.curso() == null ? SEM_CURSO : l.curso(), k -> new ArrayList<>()).add(new LinhaPauta(
                    l.numero(), l.estudante(), l.entidade(),
                    l.ficha() == null ? null : l.ficha().multiply(BigDecimal.valueOf(4)).setScale(1),
                    relatorio, l.horasValidadas(), fechada ? l.notaFinal() : null, resultado, alerta));
        }
        return porCurso.entrySet().stream().map(e -> new BlocoCurso(e.getKey(), e.getValue())).toList();
    }
}
