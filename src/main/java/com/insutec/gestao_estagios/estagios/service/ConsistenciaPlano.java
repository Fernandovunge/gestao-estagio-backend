package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.entity.PlanoModelo;
import com.insutec.gestao_estagios.estagios.entity.PlanoModeloAtividade;
import com.insutec.gestao_estagios.estagios.entity.PlanoModeloFase;

import java.util.ArrayList;
import java.util.List;

/**
 * Revisão de um Plano Base (spec 2026-11-16, etapa "Revisão"). Os avisos não impedem gravar; um plano só é
 * "completo" — e só pode ser mostrado numa vaga — sem os avisos de objetivo, atividades, resultado e critério.
 */
public final class ConsistenciaPlano {

    static final String SEM_OBJETIVO = "Falta o objetivo geral.";
    static final String SEM_ATIVIDADES = "O plano não tem atividades.";

    private ConsistenciaPlano() {
    }

    public static List<String> avisos(PlanoModelo m) {
        List<String> avisos = new ArrayList<>(emFalta(m));
        for (PlanoModeloFase f : m.getFases()) {
            if (m.getAtividades().stream().noneMatch(a -> a.getFase() == f)) {
                avisos.add("A fase «" + f.getNome() + "» não tem atividades.");
            }
        }
        return avisos;
    }

    /** O que impede mostrar o plano numa vaga. */
    public static List<String> emFalta(PlanoModelo m) {
        List<String> falta = new ArrayList<>();
        if (vazio(m.getObjetivoGeral())) {
            falta.add(SEM_OBJETIVO);
        }
        if (m.getAtividades().isEmpty()) {
            falta.add(SEM_ATIVIDADES);
        }
        for (PlanoModeloAtividade a : m.getAtividades()) {
            if (vazio(a.getResultadoEsperado())) {
                falta.add("A atividade «" + a.getTitulo() + "» não tem resultado esperado.");
            }
            if (vazio(a.getCriterioConclusao())) {
                falta.add("A atividade «" + a.getTitulo() + "» não tem critério de conclusão.");
            }
        }
        return falta;
    }

    public static boolean completo(PlanoModelo m) {
        return emFalta(m).isEmpty();
    }

    private static boolean vazio(String s) {
        return s == null || s.isBlank();
    }
}
