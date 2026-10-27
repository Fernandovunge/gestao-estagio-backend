package com.insutec.gestao_estagios.competencias.service;

import com.insutec.gestao_estagios.competencias.NormalizadorCompetencia;
import com.insutec.gestao_estagios.competencias.dto.CompetenciaResponse;
import com.insutec.gestao_estagios.competencias.entity.Competencia;
import com.insutec.gestao_estagios.competencias.repository.CompetenciaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CompetenciaService {

    private final CompetenciaRepository competenciaRepository;

    public CompetenciaService(CompetenciaRepository competenciaRepository) {
        this.competenciaRepository = competenciaRepository;
    }

    /** Reutiliza a competência do catálogo ou cria-a com o nome escrito. */
    @Transactional
    public Competencia obterOuCriar(String nome) {
        String chave = NormalizadorCompetencia.chave(nome);
        return competenciaRepository.findByNomeNormalizado(chave).orElseGet(() -> {
            Competencia nova = new Competencia();
            nova.setNome(NormalizadorCompetencia.nomeVisivel(nome));
            nova.setNomeNormalizado(chave);
            return competenciaRepository.save(nova);
        });
    }

    /** Autocompletar: no máximo 20 resultados. */
    @Transactional(readOnly = true)
    public List<CompetenciaResponse> pesquisar(String termo) {
        String parte = termo == null ? "" : NormalizadorCompetencia.chave(termo);
        return competenciaRepository.findTop20ByNomeNormalizadoContainingOrderByNome(parte)
                .stream().map(c -> new CompetenciaResponse(c.getId(), c.getNome())).toList();
    }
}
