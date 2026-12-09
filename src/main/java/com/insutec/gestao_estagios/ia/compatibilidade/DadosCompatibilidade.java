package com.insutec.gestao_estagios.ia.compatibilidade;

import com.insutec.gestao_estagios.estudantes.entity.Disponibilidade;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tudo o que a calculadora precisa, já carregado.
 *
 * @param semelhanca          cosseno estudante↔vaga; null quando o estudante não tem texto
 * @param semelhancaCursoArea cosseno curso↔área da vaga; null quando os vetores não estão prontos
 * @param niveisEstudante     nível do estudante por id de competência
 * @param soCursosIndicados   requisito obrigatório: só os cursos-alvo (elegibilidade)
 * @param anoMinimo           requisito obrigatório: ano mínimo (null = sem mínimo)
 * @param modalidadeExigida   requisito obrigatório: a modalidade da vaga
 * @param areasInteresse      nomes das áreas de interesse do estudante (CC04)
 * @param semelhancaInteresses cosseno áreas de interesse↔área da vaga; null quando não há vetor
 * @param textoPerfil         resumo e texto do CV (para as pistas da semelhança)
 */
public record DadosCompatibilidade(
        Double semelhanca,
        Double semelhancaCursoArea,
        List<CompetenciaPedida> pedidas,
        Map<Long, Short> niveisEstudante,
        Long cursoId,
        String cursoNome,
        Set<Long> cursosAlvo,
        String areaFormacao,
        Disponibilidade disponibilidade,
        String modalidadeVaga,
        String localizacaoEstudante,
        String localizacaoVaga,
        boolean aceitaDeslocar,
        boolean soCursosIndicados,
        Short anoMinimo,
        boolean modalidadeExigida,
        Short anoEstudante,
        Set<String> areasInteresse,
        Double semelhancaInteresses,
        String textoPerfil
) {
}
