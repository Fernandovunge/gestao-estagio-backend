package com.insutec.gestao_estagios.estudantes.service;

import com.insutec.gestao_estagios.ia.vetores.MarcadorVetores;
import com.insutec.gestao_estagios.competencias.NormalizadorCompetencia;
import com.insutec.gestao_estagios.competencias.entity.Competencia;
import com.insutec.gestao_estagios.competencias.service.CompetenciaService;
import com.insutec.gestao_estagios.estudantes.dto.CompetenciaNivelRequest;
import com.insutec.gestao_estagios.estudantes.dto.CompetenciaNivelResponse;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.entity.EstudanteCompetencia;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class EstudanteCompetenciaService {

    private static final int MAXIMO = 30;

    private final CompetenciaService competenciaService;
    private final EstudanteAtual estudanteAtual;
    private final MarcadorVetores marcador;

    public EstudanteCompetenciaService(CompetenciaService competenciaService,
                                       EstudanteAtual estudanteAtual,
                                       MarcadorVetores marcador) {
        this.competenciaService = competenciaService;
        this.estudanteAtual = estudanteAtual;
        this.marcador = marcador;
    }

    @Transactional
    public List<CompetenciaNivelResponse> substituirMinhas(
            Authentication autenticacao, List<CompetenciaNivelRequest> pedidas) {
        return substituir(estudanteAtual.obter(autenticacao), pedidas);
    }

    /**
     * Substitui a lista de competências do estudante.
     * As relações existentes são atualizadas no sítio (e não apagadas e
     * recriadas), porque o Hibernate insere antes de apagar e a mesma
     * chave (estudante, competência) seria inserida em duplicado.
     */
    @Transactional
    public List<CompetenciaNivelResponse> substituir(
            Estudante estudante, List<CompetenciaNivelRequest> pedidas) {

        if (pedidas.size() > MAXIMO) {
            throw new RegraNegocioException("Pode indicar no máximo 30 competências.");
        }

        Map<String, CompetenciaNivelRequest> porChave = new LinkedHashMap<>();
        for (CompetenciaNivelRequest pedida : pedidas) {
            String chave = NormalizadorCompetencia.chave(pedida.nome());
            if (porChave.putIfAbsent(chave, pedida) != null) {
                throw new RegraNegocioException("A competência \""
                        + NormalizadorCompetencia.nomeVisivel(pedida.nome()) + "\" está repetida.");
            }
        }

        Map<Long, Short> niveis = new HashMap<>();
        Map<Long, Competencia> competencias = new HashMap<>();
        for (CompetenciaNivelRequest pedida : porChave.values()) {
            Competencia competencia = competenciaService.obterOuCriar(pedida.nome());
            competencias.put(competencia.getId(), competencia);
            niveis.put(competencia.getId(), pedida.nivel().shortValue());
        }

        estudante.getCompetencias().removeIf(ec -> !niveis.containsKey(ec.getCompetencia().getId()));

        for (EstudanteCompetencia existente : estudante.getCompetencias()) {
            Long id = existente.getCompetencia().getId();
            existente.setNivel(niveis.remove(id));
        }

        niveis.forEach((id, nivel) -> estudante.getCompetencias()
                .add(new EstudanteCompetencia(estudante, competencias.get(id), nivel)));

        marcador.estudante(estudante.getId());

        return listar(estudante);
    }

    public List<CompetenciaNivelResponse> listar(Estudante estudante) {
        return estudante.getCompetencias().stream()
                .map(CompetenciaNivelResponse::de)
                .sorted(Comparator.comparing(CompetenciaNivelResponse::nome, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }
}
