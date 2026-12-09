package com.insutec.gestao_estagios.candidaturas.service;

import com.insutec.gestao_estagios.candidaturas.eventos.CandidaturaMudou;
import org.springframework.context.ApplicationEventPublisher;
import com.insutec.gestao_estagios.externos.service.EstagioExternoAtivo;
import com.insutec.gestao_estagios.candidaturas.CandidaturasProperties;
import com.insutec.gestao_estagios.ia.compatibilidade.Elegibilidade;
import com.insutec.gestao_estagios.ia.compatibilidade.Leitor;
import com.insutec.gestao_estagios.ia.compatibilidade.ServicoCompatibilidade;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import com.insutec.gestao_estagios.candidaturas.dto.CandidatarRequest;
import com.insutec.gestao_estagios.candidaturas.dto.CandidaturaResponse;
import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.documentos.dto.SituacaoDocumental;
import com.insutec.gestao_estagios.documentos.service.DocumentacaoService;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.estagios.service.CriacaoEstagio;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.service.EstudanteAtual;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.vagas.entity.EstadoVaga;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import com.insutec.gestao_estagios.vagas.repository.VagaRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.candidaturas.entity.OrigemTransicao;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/** Ações do estudante sobre as suas candidaturas. */
@Service
public class CandidaturaService {

    /** Quem regista um estágio externo não passa pelas candidaturas. */
    private final EstagioExternoAtivo externo;

    static final ZoneId LUANDA = ZoneId.of("Africa/Luanda");

    private final CandidaturaRepository candidaturaRepository;
    private final VagaRepository vagaRepository;
    private final EstudanteAtual estudanteAtual;
    private final DocumentacaoService documentacaoService;
    private final CandidaturasProperties propriedades;
    private final CandidaturaMapper mapper;
    private final AcessoCandidatura acesso;
    private final EncerramentoCandidaturas encerramento;
    private final ServicoCompatibilidade compatibilidade;
    private final EstagioRepository estagios;
    private final CriacaoEstagio criacaoEstagio;
    private final ApplicationEventPublisher eventos;

    static final String VAGA_PREENCHIDA = "Encerrada automaticamente: a vaga foi preenchida.";

    public CandidaturaService(CandidaturaRepository candidaturaRepository,
                              VagaRepository vagaRepository,
                              EstudanteAtual estudanteAtual,
                              DocumentacaoService documentacaoService,
                              CandidaturasProperties propriedades,
                              CandidaturaMapper mapper,
                              AcessoCandidatura acesso,
                              EncerramentoCandidaturas encerramento,
                              ServicoCompatibilidade compatibilidade,
                              EstagioRepository estagios,
                              CriacaoEstagio criacaoEstagio,
                              EstagioExternoAtivo externo,
                              ApplicationEventPublisher eventos) {
        this.eventos = eventos;
        this.candidaturaRepository = candidaturaRepository;
        this.vagaRepository = vagaRepository;
        this.externo = externo;
        this.estudanteAtual = estudanteAtual;
        this.documentacaoService = documentacaoService;
        this.propriedades = propriedades;
        this.mapper = mapper;
        this.acesso = acesso;
        this.encerramento = encerramento;
        this.compatibilidade = compatibilidade;
        this.estagios = estagios;
        this.criacaoEstagio = criacaoEstagio;
    }

    /**
     * O estudante aceita a oferta. A vaga fica bloqueada durante a confirmação
     * para que pedidos simultâneos não ultrapassem os lugares.
     */
    @Transactional
    public CandidaturaResponse confirmar(Long id, Authentication autor) {
        Candidatura c = acesso.doEstudante(id, autor);
        // Com um estágio externo pedido ou aprovado não se aceitam ofertas (um só estágio por estudante).
        externo.exigirSemExterno(c.getEstudante().getId());
        Vaga vaga = vagaRepository.findByIdParaAtualizar(c.getVaga().getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Vaga não encontrada."));

        if (c.getEstado() == EstadoCandidatura.APROVADA
                && c.getPrazoResposta() != null && c.getPrazoResposta().isBefore(Instant.now())) {
            encerramento.expirarEmNovaTransacao(c.getId());
            throw new RegraNegocioException("O prazo para responder a esta oferta terminou.");
        }
        if (c.getEstado() == EstadoCandidatura.APROVADA && confirmadas(vaga) >= vaga.getNumeroVagas()) {
            encerramento.encerrarEmNovaTransacao(c.getId(), VAGA_PREENCHIDA);
            throw new RegraNegocioException("A vaga já foi preenchida.");
        }

        Usuario estudante = c.getEstudante().getUsuario();
        c.mudarPara(EstadoCandidatura.CONFIRMADA, "confirmar", OrigemTransicao.ESTUDANTE, estudante, null);
        candidaturaRepository.save(c);
        eventos.publishEvent(new CandidaturaMudou(c.getId(), EstadoCandidatura.CONFIRMADA, estudante.getId()));
        // Fase 4: o estágio nasce aqui; se falhar, a confirmação desfaz-se.
        criacaoEstagio.criar(c);
        encerramento.retirarOutras(c);

        if (confirmadas(vaga) >= vaga.getNumeroVagas()) {
            vaga.setEstado(EstadoVaga.ENCERRADA);
            encerramento.encerrarAtivasDaVaga(vaga.getId(), VAGA_PREENCHIDA);
        }
        return mapper.paraEstudante(c);
    }

    @Transactional
    public CandidaturaResponse recusar(Long id, Authentication autor) {
        return responder(id, EstadoCandidatura.RECUSADA, "recusar", autor);
    }

    @Transactional
    public CandidaturaResponse desistir(Long id, Authentication autor) {
        return responder(id, EstadoCandidatura.DESISTIU, "desistir de", autor);
    }

    private CandidaturaResponse responder(Long id, EstadoCandidatura destino, String acao, Authentication autor) {
        Candidatura c = acesso.doEstudante(id, autor);
        Usuario estudante = c.getEstudante().getUsuario();
        c.mudarPara(destino, acao, OrigemTransicao.ESTUDANTE, estudante, null);
        Candidatura gravada = candidaturaRepository.save(c);
        eventos.publishEvent(new CandidaturaMudou(c.getId(), destino, estudante.getId()));
        return mapper.paraEstudante(gravada);
    }

    private long confirmadas(Vaga vaga) {
        return candidaturaRepository.countByVaga_IdAndEstadoIn(vaga.getId(), EnumSet.of(EstadoCandidatura.CONFIRMADA));
    }

    /** Regras pela ordem da spec (secção 2): a primeira que falhar define o erro. */
    @Transactional
    public CandidaturaResponse candidatar(Long vagaId, CandidatarRequest request, Authentication autor) {
        Estudante estudante = estudanteAtual.obter(autor);
        externo.exigirSemExterno(estudante.getId());
        Vaga vaga = vagaRepository.findById(vagaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Vaga não encontrada."));

        if (!aberta(vaga)) {
            throw new RegraNegocioException("A vaga não está aberta a candidaturas.");
        }
        if (candidaturaRepository.countByVaga_IdAndEstadoIn(vagaId, EstadoCandidatura.OCUPAM_LUGAR) >= vaga.getNumeroVagas()) {
            throw new RegraNegocioException("Esta vaga já não tem lugares disponíveis.");
        }
        // Só um estágio interrompido liberta o estudante para novas candidaturas.
        if (estagios.existsByEstudante_IdAndEstadoNot(estudante.getId(), EstadoEstagio.INTERROMPIDO)) {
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
        Elegibilidade.Resultado elegibilidade = compatibilidade.elegibilidade(estudante, vaga, Leitor.ESTUDANTE);
        if (!elegibilidade.elegivel()) {
            throw new RegraNegocioException(
                    "Não cumpre os requisitos obrigatórios: " + String.join(" ", elegibilidade.motivos()));
        }
        SituacaoDocumental documentacao = documentacaoService.situacao(estudante.getId());
        if (!documentacao.podeCandidatar()) {
            throw new RegraNegocioException(
                    "A sua documentação não permite candidatar-se: " + motivo(documentacao) + ".");
        }

        Candidatura candidatura = Candidatura.nova(vaga, estudante, request.mensagem(), estudante.getUsuario());
        candidatura.setElegivel(true);
        // Fica null se os vetores ainda não estiverem prontos; a tarefa da IA preenche-a depois.
        candidatura.definirCompatibilidade(ServicoCompatibilidade.valorParaGravar(
                compatibilidade.calcular(estudante, vaga, Leitor.EMPRESA)));
        Candidatura gravada = candidaturaRepository.save(candidatura);
        eventos.publishEvent(new CandidaturaMudou(gravada.getId(), EstadoCandidatura.SUBMETIDA,
                estudante.getUsuario().getId()));
        return mapper.paraEstudante(gravada);
    }

    private static boolean aberta(Vaga vaga) {
        return RegrasVaga.aberta(vaga, LocalDate.now(LUANDA));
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
