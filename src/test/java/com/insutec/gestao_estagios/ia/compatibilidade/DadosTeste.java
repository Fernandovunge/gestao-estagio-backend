package com.insutec.gestao_estagios.ia.compatibilidade;

import com.insutec.gestao_estagios.estudantes.entity.Disponibilidade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Dados variáveis para os testes; por omissão o estudante e a vaga coincidem em tudo menos competências. */
final class DadosTeste {
    Double semelhanca = 0.85;
    Double semelhancaCursoArea = 0.85;
    List<CompetenciaPedida> pedidas = new ArrayList<>();
    Map<Long, Short> niveis = new HashMap<>();
    Long cursoId = 1L;
    String cursoNome = "Engenharia Informática";
    Set<Long> cursosAlvo = new HashSet<>();
    String area = "Informática";
    Disponibilidade disponibilidade = Disponibilidade.PRESENCIAL;
    String modalidade = "PRESENCIAL";
    String locEstudante = "Luanda";
    String locVaga = "Luanda";
    boolean aceitaDeslocar = false;
    boolean soCursosIndicados = false;
    Short anoMinimo = null;
    boolean modalidadeExigida = false;
    Short anoEstudante = 4;
    Set<String> areasInteresse = new HashSet<>(Set.of("Informática"));
    Double semelhancaInteresses = 0.85;
    String textoPerfil = "Gosto de resolver problemas.";

    DadosTeste pede(long id, String nome, boolean obrigatoria, int nivel) {
        pedidas.add(new CompetenciaPedida(id, nome, obrigatoria, nivel));
        return this;
    }

    DadosTeste tem(long id, int nivel) {
        niveis.put(id, (short) nivel);
        return this;
    }

    DadosCompatibilidade dados() {
        return new DadosCompatibilidade(semelhanca, semelhancaCursoArea, pedidas, niveis, cursoId, cursoNome,
                cursosAlvo, area, disponibilidade, modalidade, locEstudante, locVaga, aceitaDeslocar,
                soCursosIndicados, anoMinimo, modalidadeExigida, anoEstudante, areasInteresse, semelhancaInteresses,
                textoPerfil);
    }
}
