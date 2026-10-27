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
        boolean aceitaDeslocar
) {
}
