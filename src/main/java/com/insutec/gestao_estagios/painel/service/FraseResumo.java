package com.insutec.gestao_estagios.painel.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** A frase de resumo do painel da coordenação, montada por regras fixas. */
public final class FraseResumo {

    /** Quantos pontos abaixo da taxa geral um curso tem de ficar para merecer atenção. */
    private static final double PONTOS_ATENCAO = 15.0;

    public record Dados(long comEstagio, long estudantes, Long diferencaAnoAnterior, Integer meta,
                        String cursoAtencao, Integer pctCursoAtencao, long semOrientador) {
    }

    public record CursoTaxa(String nome, long comEstagio, long estudantes) {
    }

    public record CursoAtencao(String nome, int pct) {
    }

    private FraseResumo() {
    }

    public static String montar(Dados d) {
        List<String> frases = new ArrayList<>();
        if (d.diferencaAnoAnterior() != null) {
            frases.add(comparacao(d.diferencaAnoAnterior()));
        }
        if (d.meta() != null) {
            long faltam = (long) Math.ceil(d.meta() * d.estudantes() / 100.0) - d.comEstagio();
            if (faltam > 0) {
                frases.add((faltam == 1 ? "Falta 1 estudante" : "Faltam " + faltam + " estudantes")
                        + " para a meta de " + d.meta() + "%");
            }
        }
        if (d.cursoAtencao() != null && d.pctCursoAtencao() != null) {
            frases.add("Atenção a " + d.cursoAtencao() + ": " + d.pctCursoAtencao() + "% com estágio");
        }
        if (d.semOrientador() > 0) {
            frases.add(d.semOrientador() == 1 ? "1 estágio sem orientador" : d.semOrientador() + " estágios sem orientador");
        }
        if (frases.isEmpty()) {
            frases.add(d.comEstagio() + " de " + d.estudantes() + " estudantes já têm estágio");
        }
        return String.join(". ", frases.subList(0, Math.min(2, frases.size()))) + ".";
    }

    private static String comparacao(long diferenca) {
        if (diferenca == 0) {
            return "O mesmo número de estudantes com estágio do que no ano passado";
        }
        long n = Math.abs(diferenca);
        return (diferenca > 0 ? "Mais " : "Menos ") + n + (n == 1 ? " estudante" : " estudantes")
                + " com estágio do que no ano passado, na mesma data";
    }

    /** O curso com a taxa mais baixa entre os que ficam pelo menos 15 pontos abaixo da taxa geral. */
    public static Optional<CursoAtencao> cursoAtencao(List<CursoTaxa> cursos, double taxaGeral) {
        return cursos.stream()
                .filter(c -> c.estudantes() > 0)
                .filter(c -> taxa(c) <= taxaGeral - PONTOS_ATENCAO)
                .min(Comparator.comparingDouble(FraseResumo::taxa))
                .map(c -> new CursoAtencao(c.nome(), (int) Math.round(taxa(c))));
    }

    private static double taxa(CursoTaxa c) {
        return c.comEstagio() * 100.0 / c.estudantes();
    }
}
