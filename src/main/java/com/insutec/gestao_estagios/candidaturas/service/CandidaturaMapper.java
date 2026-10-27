package com.insutec.gestao_estagios.candidaturas.service;

import com.insutec.gestao_estagios.candidaturas.dto.CandidaturaResponse;
import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.Entrevista;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import org.springframework.stereotype.Component;

@Component
public class CandidaturaMapper {

    /** Para o estudante: sem observações internas da empresa. */
    public CandidaturaResponse paraEstudante(Candidatura c) {
        return converter(c, false);
    }

    /** Para a empresa e a coordenação. */
    public CandidaturaResponse completa(Candidatura c) {
        return converter(c, true);
    }

    private CandidaturaResponse converter(Candidatura c, boolean comObservacoes) {
        Vaga v = c.getVaga();
        Estudante e = c.getEstudante();
        Entrevista ent = c.getEntrevista();
        return new CandidaturaResponse(
                c.getId(),
                new CandidaturaResponse.VagaResumo(v.getId(), v.getTitulo(),
                        v.getEmpresa().getId(), v.getEmpresa().getNome()),
                new CandidaturaResponse.EstudanteResumo(e.getId(), e.getUsuario().getNomeCompleto(),
                        e.getNumeroEstudante(), e.getCurso() == null ? null : e.getCurso().getNome()),
                c.getEstado(),
                c.getMensagem(),
                c.getSubmetidaEm(),
                c.getAtualizadaEm(),
                c.getPrazoResposta(),
                ent == null ? null : new CandidaturaResponse.EntrevistaResponse(
                        ent.getDataHora(), ent.getFormato(), ent.getLocal(), ent.getLink(), ent.getNotas()),
                comObservacoes ? c.getObservacoesInternas() : null,
                c.getCompatibilidade());
    }
}
