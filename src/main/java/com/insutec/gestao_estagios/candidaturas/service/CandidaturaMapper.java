package com.insutec.gestao_estagios.candidaturas.service;

import com.insutec.gestao_estagios.candidaturas.dto.CandidaturaResponse;
import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.Entrevista;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import org.springframework.stereotype.Component;

@Component
public class CandidaturaMapper {

    private final EstagioRepository estagios;

    public CandidaturaMapper(EstagioRepository estagios) {
        this.estagios = estagios;
    }

    /** Para o estudante: sem observações internas da empresa; numa confirmada, diz se o estágio foi interrompido. */
    public CandidaturaResponse paraEstudante(Candidatura c) {
        Estagio interrompido = c.getEstado() != EstadoCandidatura.CONFIRMADA ? null
                : estagios.findByCandidatura_Id(c.getId())
                        .filter(e -> e.getEstado() == EstadoEstagio.INTERROMPIDO).orElse(null);
        return converter(c, false, interrompido);
    }

    /** Para a empresa e a coordenação (veem a interrupção no próprio estágio). */
    public CandidaturaResponse completa(Candidatura c) {
        return converter(c, true, null);
    }

    private CandidaturaResponse converter(Candidatura c, boolean comObservacoes, Estagio interrompido) {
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
                c.getCompatibilidade(),
                c.getElegivel(),
                interrompido != null,
                interrompido == null ? null : interrompido.getMotivoInterrupcao(),
                interrompido == null ? null : interrompido.getInterrompidoEm());
    }
}
