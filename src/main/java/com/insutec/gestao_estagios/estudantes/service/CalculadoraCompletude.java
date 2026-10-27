package com.insutec.gestao_estagios.estudantes.service;

import com.insutec.gestao_estagios.documentos.dto.SituacaoDocumental;
import com.insutec.gestao_estagios.estudantes.dto.CompletudeResponse;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Percentagem do perfil preenchido: 9 itens com o mesmo peso. */
public final class CalculadoraCompletude {

    private CalculadoraCompletude() {
    }

    public static CompletudeResponse calcular(Estudante e, SituacaoDocumental documentacao) {
        Map<String, Boolean> itens = new LinkedHashMap<>();
        itens.put("Curso", e.getCurso() != null);
        itens.put("Ano curricular", e.getAnoCurricular() != null);
        itens.put("Resumo", preenchido(e.getResumo()));
        itens.put("Localização", preenchido(e.getLocalizacao()));
        itens.put("Disponibilidade", e.getDisponibilidade() != null);
        itens.put("Pelo menos 3 competências", e.getCompetencias().size() >= 3);
        itens.put("Pelo menos 1 idioma", !e.getIdiomas().isEmpty());
        itens.put("CV", e.getCv() != null);
        itens.put("Documentos obrigatórios", documentacao.obrigatoriosEmFalta().isEmpty());

        List<String> emFalta = new ArrayList<>();
        itens.forEach((rotulo, cumprido) -> {
            if (!cumprido) {
                emFalta.add(rotulo);
            }
        });

        int cumpridos = itens.size() - emFalta.size();
        int percentagem = (int) Math.round(cumpridos * 100.0 / itens.size());
        return new CompletudeResponse(percentagem, List.copyOf(emFalta));
    }

    private static boolean preenchido(String texto) {
        return texto != null && !texto.isBlank();
    }
}
