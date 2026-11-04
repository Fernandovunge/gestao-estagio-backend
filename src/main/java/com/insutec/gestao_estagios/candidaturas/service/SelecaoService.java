package com.insutec.gestao_estagios.candidaturas.service;

import com.insutec.gestao_estagios.candidaturas.eventos.CandidaturaMudou;
import org.springframework.context.ApplicationEventPublisher;
import com.insutec.gestao_estagios.candidaturas.CandidaturasProperties;
import com.insutec.gestao_estagios.candidaturas.dto.AprovarRequest;
import com.insutec.gestao_estagios.candidaturas.dto.CandidaturaResponse;
import com.insutec.gestao_estagios.candidaturas.dto.DecisaoRequest;
import com.insutec.gestao_estagios.candidaturas.dto.EntrevistaRequest;
import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.Entrevista;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.entity.FormatoEntrevista;
import com.insutec.gestao_estagios.candidaturas.entity.OrigemTransicao;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumSet;

/** Ações da empresa na seleção: entrevista, triagem, reprovação e aprovação. */
@Service
public class SelecaoService {

    private static final ZoneId LUANDA = ZoneId.of("Africa/Luanda");

    private final AcessoCandidatura acesso;
    private final CandidaturaRepository candidaturaRepository;
    private final UsuarioAtual usuarioAtual;
    private final CandidaturaMapper mapper;
    private final CandidaturasProperties propriedades;
    private final EncerramentoCandidaturas encerramento;
    private final ApplicationEventPublisher eventos;

    public SelecaoService(AcessoCandidatura acesso, CandidaturaRepository candidaturaRepository,
                          UsuarioAtual usuarioAtual, CandidaturaMapper mapper,
                          CandidaturasProperties propriedades, EncerramentoCandidaturas encerramento,
                          ApplicationEventPublisher eventos) {
        this.eventos = eventos;
        this.acesso = acesso;
        this.candidaturaRepository = candidaturaRepository;
        this.usuarioAtual = usuarioAtual;
        this.mapper = mapper;
        this.propriedades = propriedades;
        this.encerramento = encerramento;
    }

    /** Marca a entrevista (SUBMETIDA) ou reagenda-a (EM_ENTREVISTA). */
    @Transactional
    public CandidaturaResponse marcarEntrevista(Long id, EntrevistaRequest request, Authentication autor) {
        Candidatura c = acesso.daEmpresa(id, autor);
        EstadoCandidatura estado = c.getEstado();
        if (estado != EstadoCandidatura.SUBMETIDA && estado != EstadoCandidatura.EM_ENTREVISTA) {
            throw new RegraNegocioException(
                    "Não é possível marcar a entrevista de uma candidatura no estado " + estado + ".");
        }
        validar(request);
        Usuario autorUsuario = usuarioAtual.usuario(autor);

        Entrevista entrevista = c.getEntrevista();
        if (entrevista == null) {
            entrevista = new Entrevista();
            entrevista.setCandidatura(c);
            c.setEntrevista(entrevista);
        }
        entrevista.setDataHora(request.dataHora().toInstant());
        entrevista.setFormato(request.formato());
        entrevista.setLocal(request.formato() == FormatoEntrevista.PRESENCIAL ? request.local().trim() : null);
        entrevista.setLink(request.formato() == FormatoEntrevista.ONLINE ? request.link().trim() : null);
        entrevista.setNotas(opcional(request.notas()));

        if (estado == EstadoCandidatura.SUBMETIDA) {
            c.mudarPara(EstadoCandidatura.EM_ENTREVISTA, "marcar a entrevista de",
                    OrigemTransicao.EMPRESA, autorUsuario, null);
        } else {
            c.registarNota("Entrevista reagendada.", OrigemTransicao.EMPRESA, autorUsuario);
        }
        Candidatura gravada = candidaturaRepository.save(c);
        eventos.publishEvent(new CandidaturaMudou(c.getId(), EstadoCandidatura.EM_ENTREVISTA, autorUsuario.getId()));
        return mapper.completa(gravada);
    }

    /**
     * Aprova depois da entrevista, com prazo de resposta para o estudante.
     * Só há oferta se houver lugar livre (confirmadas + ofertas pendentes
     * menos que o número de vagas), para que qualquer oferta possa ser confirmada.
     */
    @Transactional
    public CandidaturaResponse aprovar(Long id, AprovarRequest request, Authentication autor) {
        Candidatura c = acesso.daEmpresa(id, autor);
        if (c.getEstado() != EstadoCandidatura.EM_ENTREVISTA) {
            throw new RegraNegocioException(
                    "Não é possível aprovar uma candidatura no estado " + c.getEstado() + ".");
        }

        LocalDate hoje = LocalDate.now(LUANDA);
        LocalDate prazo = request == null || request.prazoResposta() == null
                ? hoje.plusDays(propriedades.getPrazoRespostaPadraoDias())
                : request.prazoResposta();
        if (prazo.isBefore(hoje) || prazo.isAfter(hoje.plusDays(propriedades.getPrazoRespostaMaximoDias()))) {
            throw new RegraNegocioException("O prazo de resposta deve estar entre hoje e "
                    + propriedades.getPrazoRespostaMaximoDias() + " dias.");
        }

        // Ofertas desta vaga com o prazo já terminado expiram já, sem esperar
        // pela tarefa de hora a hora, para libertarem o lugar.
        Instant agora = Instant.now();
        candidaturaRepository.findByVaga_IdAndEstadoIn(c.getVaga().getId(), EnumSet.of(EstadoCandidatura.APROVADA))
                .forEach(oferta -> encerramento.expirarSeVencida(oferta, agora));

        long ocupados = candidaturaRepository.countByVaga_IdAndEstadoIn(c.getVaga().getId(),
                EnumSet.of(EstadoCandidatura.CONFIRMADA, EstadoCandidatura.APROVADA));
        if (ocupados >= c.getVaga().getNumeroVagas()) {
            throw new RegraNegocioException("Não há lugares disponíveis nesta vaga para mais ofertas.");
        }

        String observacoes = opcional(request == null ? null : request.observacoes());
        Usuario quem = usuarioAtual.usuario(autor);
        c.mudarPara(EstadoCandidatura.APROVADA, "aprovar", OrigemTransicao.EMPRESA, quem, observacoes);
        c.setObservacoesInternas(observacoes);
        c.setPrazoResposta(prazo.atTime(23, 59, 59).atZone(LUANDA).toInstant());
        Candidatura gravada = candidaturaRepository.save(c);
        eventos.publishEvent(new CandidaturaMudou(c.getId(), EstadoCandidatura.APROVADA, quem.getId()));
        return mapper.completa(gravada);
    }

    @Transactional
    public CandidaturaResponse naoSelecionar(Long id, DecisaoRequest request, Authentication autor) {
        return decidir(id, EstadoCandidatura.NAO_SELECIONADA, "rejeitar na triagem", request, autor);
    }

    @Transactional
    public CandidaturaResponse reprovar(Long id, DecisaoRequest request, Authentication autor) {
        return decidir(id, EstadoCandidatura.REPROVADA, "reprovar", request, autor);
    }

    private CandidaturaResponse decidir(Long id, EstadoCandidatura destino, String acao,
                                        DecisaoRequest request, Authentication autor) {
        Candidatura c = acesso.daEmpresa(id, autor);
        String observacoes = opcional(request == null ? null : request.observacoes());
        Usuario quem = usuarioAtual.usuario(autor);
        c.mudarPara(destino, acao, OrigemTransicao.EMPRESA, quem, observacoes);
        c.setObservacoesInternas(observacoes);
        Candidatura gravada = candidaturaRepository.save(c);
        eventos.publishEvent(new CandidaturaMudou(c.getId(), destino, quem.getId()));
        return mapper.completa(gravada);
    }

    private static void validar(EntrevistaRequest r) {
        if (!r.dataHora().toInstant().isAfter(Instant.now())) {
            throw new RegraNegocioException("A entrevista tem de ser marcada para uma data futura.");
        }
        if (r.formato() == FormatoEntrevista.PRESENCIAL && (r.local() == null || r.local().isBlank())) {
            throw new RegraNegocioException("Indique o local da entrevista presencial.");
        }
        if (r.formato() == FormatoEntrevista.ONLINE
                && (r.link() == null || !r.link().trim().startsWith("https://"))) {
            throw new RegraNegocioException("Indique um link https:// para a entrevista online.");
        }
    }

    static String opcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
