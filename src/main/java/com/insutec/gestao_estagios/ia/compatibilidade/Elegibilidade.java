package com.insutec.gestao_estagios.ia.compatibilidade;

import com.insutec.gestao_estagios.estudantes.entity.Disponibilidade;

import java.util.ArrayList;
import java.util.List;

/**
 * Fase 1 da monografia (2.5.2): o estudante cumpre os requisitos obrigatórios da vaga? Quem não cumpre fica fora
 * da classificação e não se pode candidatar. Competências em falta não excluem (decisão de 2026-12-10): só baixam
 * o CC02. A documentação continua a ser a que a candidatura já exige.
 */
public final class Elegibilidade {

    public record Resultado(boolean elegivel, List<String> motivos) {
    }

    private Elegibilidade() {
    }

    public static Resultado avaliar(DadosCompatibilidade d, Leitor leitor) {
        boolean estudante = leitor == Leitor.ESTUDANTE;
        List<String> motivos = new ArrayList<>();

        if (d.soCursosIndicados() && d.cursosAlvo() != null && !d.cursosAlvo().isEmpty()) {
            if (d.cursoId() == null) {
                motivos.add(estudante ? "Indique o seu curso no perfil." : "O estudante não indicou o curso.");
            } else if (!d.cursosAlvo().contains(d.cursoId())) {
                motivos.add(estudante ? "A vaga só aceita os cursos indicados pela empresa."
                        : "A vaga só aceita os cursos indicados; o curso do estudante não está entre eles.");
            }
        }

        if (d.anoMinimo() != null) {
            if (d.anoEstudante() == null) {
                motivos.add(estudante ? "Indique o seu ano no perfil." : "O estudante não indicou o ano.");
            } else if (d.anoEstudante() < d.anoMinimo()) {
                motivos.add("A vaga exige o " + d.anoMinimo() + ".º ano; "
                        + (estudante ? "indicou o " : "o estudante está no ") + d.anoEstudante() + ".º.");
            }
        }

        String modalidade = d.modalidadeVaga();
        if (d.modalidadeExigida() && ("PRESENCIAL".equals(modalidade) || "HIBRIDO".equals(modalidade))
                && d.disponibilidade() == Disponibilidade.REMOTO && !d.aceitaDeslocar()) {
            motivos.add("A vaga exige trabalho " + ("PRESENCIAL".equals(modalidade) ? "presencial" : "híbrido")
                    + (estudante ? " e prefere remoto sem se deslocar." : " e o estudante prefere remoto sem se deslocar."));
        }

        return new Resultado(motivos.isEmpty(), List.copyOf(motivos));
    }
}
