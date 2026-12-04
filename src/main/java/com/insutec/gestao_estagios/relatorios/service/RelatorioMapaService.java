package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;

import com.insutec.gestao_estagios.relatorios.repository.RelatorioMapaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Monta o Mapa Geral de Estágios (consulta no {@link RelatorioMapaRepository}): uma linha por estudante da instituição que tem um estágio do ano — confirmado no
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

    private final RelatorioMapaRepository repositorio;

    public RelatorioMapaService(RelatorioMapaRepository repositorio) {
        this.repositorio = repositorio;
    }

    @Transactional(readOnly = true)
    public List<LinhaMapa> recolher(Ambito a) {
        return repositorio.estudantes(a).stream().map(l -> new LinhaMapa(l.estudanteId(), l.numero(), l.estudante(),
                l.curso() == null ? RelatorioPautaService.SEM_CURSO : l.curso(),
                estado(l.estado(), l.estadoAvaliacao(), l.resultado(), l.pedidoPendente()),
                l.entidade(), l.orientador(), l.inicio(), l.fim(), l.estagioId())).toList();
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
