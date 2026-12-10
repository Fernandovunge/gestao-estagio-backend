package com.insutec.gestao_estagios.ia.vetores;

import com.insutec.gestao_estagios.cursos.entity.Curso;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.entity.NivelIdioma;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/** Textos que geram cada vetor (spec da Fase 3, §2). Partes vazias são omitidas. */
@Component
public class ComposicaoTextos {

    /** Máximo aceite pelo serviço de IA por texto. */
    public static final int MAX_CARACTERES = 50_000;

    public String estudante(Estudante e) {
        List<String> partes = new ArrayList<>();
        if (e.getCurso() != null) {
            partes.add(e.getCurso().getNome());
        }
        partes.add(e.getResumo());
        if (!e.getCompetencias().isEmpty()) {
            partes.add("Competências: " + String.join(", ", e.getCompetencias().stream()
                    .map(c -> c.getCompetencia().getNome() + " (nível " + c.getNivel() + ")")
                    .sorted().toList()));
        }
        if (!e.getIdiomas().isEmpty()) {
            partes.add("Idiomas: " + String.join(", ", e.getIdiomas().stream()
                    .map(i -> i.getIdioma() + " (" + nivel(i.getNivel()) + ")")
                    .sorted().toList()));
        }
        if (Boolean.TRUE.equals(e.getCvTextoLegivel())) {
            partes.add(e.getCvTexto());
        }
        return juntar(partes);
    }

    /** As áreas de interesse do estudante, uma por linha, por ordem alfabética (vazio = sem áreas). */
    public String interesses(Estudante e) {
        return juntar(e.getAreasInteresse().stream().map(a -> a.getNome()).sorted().toList());
    }

    public String vaga(Vaga v) {
        List<String> partes = new ArrayList<>();
        partes.add(v.getTitulo());
        partes.add(v.getDescricao());
        partes.add(v.getRequisitos());
        if (v.getAreaFormacao() != null && !v.getAreaFormacao().isBlank()) {
            partes.add("Área: " + v.getAreaFormacao().trim());
        }
        if (!v.getCompetencias().isEmpty()) {
            partes.add("Competências: " + String.join(", ", v.getCompetencias().stream()
                    .map(c -> c.getCompetencia().getNome()).sorted().toList()));
        }
        return juntar(partes);
    }

    public String area(Vaga v) {
        return juntar(List.of(v.getAreaFormacao() == null ? "" : v.getAreaFormacao()));
    }

    public String curso(Curso c) {
        return juntar(List.of(c.getNome() == null ? "" : c.getNome()));
    }

    public static String hash(String texto) {
        try {
            byte[] resumo = MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(resumo);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Junta as partes e corta no fim (o CV é a última parte do estudante, por isso é o primeiro a ser cortado). */
    private static String juntar(List<String> partes) {
        String texto = String.join("\n", partes.stream()
                .filter(p -> p != null && !p.isBlank())
                .map(String::trim)
                .toList());
        if (texto.codePointCount(0, texto.length()) <= MAX_CARACTERES) {
            return texto;
        }
        return texto.substring(0, texto.offsetByCodePoints(0, MAX_CARACTERES));
    }

    private static String nivel(NivelIdioma nivel) {
        if (nivel == null) {
            return "nível não indicado";
        }
        return switch (nivel) {
            case BASICO -> "básico";
            case INTERMEDIO -> "intermédio";
            case AVANCADO -> "avançado";
            case NATIVO -> "nativo";
        };
    }
}
