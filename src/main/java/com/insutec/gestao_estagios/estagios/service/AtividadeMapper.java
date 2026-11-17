package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.competencias.entity.Competencia;
import com.insutec.gestao_estagios.estagios.dto.AtividadeResponse;
import com.insutec.gestao_estagios.estagios.entity.Atividade;
import com.insutec.gestao_estagios.estagios.entity.AtividadeTarefa;
import com.insutec.gestao_estagios.estagios.entity.SubmissaoAtividade;

final class AtividadeMapper {

    private AtividadeMapper() {
    }

    static AtividadeResponse paraResponse(Atividade a) {
        SubmissaoAtividade u = a.ultimaSubmissao();
        return new AtividadeResponse(a.getId(), a.getOrdem(), a.getTitulo(), a.getDescricao(), a.getPrazo(), a.getEstado(),
                u == null ? null : u.getSubmetidaEm(),
                u == null ? null : u.getDecisao(),
                u == null ? null : u.getComentario(),
                a.getSubmissoes().size(),
                a.getMotivoCancelamento(),
                a.getFase() == null ? null : a.getFase().getId(),
                a.getCodigo(), a.getObjetivo(),
                a.getCompetencias().stream().map(Competencia::getNome).toList(),
                a.getOrientacoes(), a.getDataInicioPrevista(), a.getResponsavel(), a.getResultadoEsperado(),
                a.getCriterioConclusao(), a.getEvidencia(), a.getIniciadaEm(), a.getConcluidaEm(),
                (int) a.getTarefas().stream().filter(AtividadeTarefa::isFeita).count(),
                a.getTarefas().size());
    }
}
