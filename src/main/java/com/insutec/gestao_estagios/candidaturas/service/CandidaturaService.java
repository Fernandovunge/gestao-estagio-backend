package com.insutec.gestao_estagios.candidaturas.service;

import com.insutec.gestao_estagios.candidaturas.CandidaturasProperties;
import com.insutec.gestao_estagios.candidaturas.dto.CandidatarRequest;
import com.insutec.gestao_estagios.candidaturas.dto.CandidaturaResponse;
import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.documentos.dto.SituacaoDocumental;
import com.insutec.gestao_estagios.documentos.service.DocumentacaoService;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.service.EstudanteAtual;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.vagas.entity.EstadoVaga;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import com.insutec.gestao_estagios.vagas.repository.VagaRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Ações do estudante sobre as suas candidaturas. */
@Service
public class CandidaturaService {

    static final ZoneId LUANDA = ZoneId.of("Africa/Luanda");

    private final CandidaturaRepository candidaturaRepository;
    private final VagaRepository vagaRepository;
    private final EstudanteAtual estudanteAtual;
    private final DocumentacaoService documentacaoService;
    private final CandidaturasProperties propriedades;
    private final CandidaturaMapper mapper;

    public CandidaturaService(CandidaturaRepository candidaturaRepository,
                              VagaRepository vagaRepository,
                              EstudanteAtual estudanteAtual,
                              DocumentacaoService documentacaoService,
                              CandidaturasProperties propriedades,
                              CandidaturaMapper mapper) {
        this.candidaturaRepository = candidaturaRepository;
        this.vagaRepository = vagaRepository;
        this.estudanteAtual = estudanteAtual;
        this.documentacaoService = documentacaoService;
        this.propriedades = propriedades;
        this.mapper = mapper;
    }

    /** Regras pela ordem da spec (secção 2): a primeira que falhar define o erro. */
    @Transactional
    public CandidaturaResponse candidatar(Long vagaId, CandidatarRequest request, Authentication autor) {
        Estudante estudante = estudanteAtual.obter(autor);
        Vaga vaga = vagaRepository.findById(vagaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Vaga não encontrada."));

        if (!aberta(vaga)) {
            throw new RegraNegocioException("A vaga não está aberta a candidaturas.");
        }
        if (candidaturaRepository.existsByEstudante_IdAndEstado(estudante.getId(), EstadoCandidatura.CONFIRMADA)) {
            throw new RegraNegocioException("Já confirmou um estágio e não pode candidatar-se a outras vagas.");
        }
        if (candidaturaRepository.existsByVaga_IdAndEstudante_Id(vagaId, estudante.getId())) {
            throw new RecursoDuplicadoException("Já se candidatou a esta vaga.");
        }
        if (candidaturaRepository.countByEstudante_IdAndEstadoIn(estudante.getId(), EstadoCandidatura.ATIVOS)
                >= propriedades.getMaxAtivas()) {
            throw new RegraNegocioException(
                    "Atingiu o limite de " + propriedades.getMaxAtivas() + " candidaturas ativas.");
        }
        SituacaoDocumental documentacao = documentacaoService.situacao(estudante.getId());
        if (!documentacao.podeCandidatar()) {
            throw new RegraNegocioException(
                    "A sua documentação não permite candidatar-se: " + motivo(documentacao) + ".");
        }

        Candidatura candidatura = Candidatura.nova(vaga, estudante, request.mensagem(), estudante.getUsuario());
        return mapper.paraEstudante(candidaturaRepository.save(candidatura));
    }

    private static boolean aberta(Vaga vaga) {
        return vaga.getEstado() == EstadoVaga.PUBLICADA
                && Boolean.TRUE.equals(vaga.getEmpresa().getContaAtiva())
                && vaga.getEmpresa().getEstadoAprovacao() == EstadoAprovacaoEmpresa.APROVADA
                && !vaga.getDataLimiteCandidatura().isBefore(LocalDate.now(LUANDA));
    }

    private static String motivo(SituacaoDocumental s) {
        List<String> partes = new ArrayList<>();
        if (!s.obrigatoriosEmFalta().isEmpty()) {
            partes.add("em falta: " + String.join(", ", s.obrigatoriosEmFalta()));
        }
        if (!s.rejeitados().isEmpty()) {
            partes.add("rejeitados: " + String.join(", ", s.rejeitados()));
        }
        return String.join("; ", partes);
    }
}
