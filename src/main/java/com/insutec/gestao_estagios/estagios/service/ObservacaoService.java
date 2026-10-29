package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.EstagiosProperties;
import com.insutec.gestao_estagios.estagios.dto.ObservacaoRequest;
import com.insutec.gestao_estagios.estagios.dto.ObservacaoResponse;
import com.insutec.gestao_estagios.estagios.dto.Ref;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.Observacao;
import com.insutec.gestao_estagios.estagios.entity.RegistoDiario;
import com.insutec.gestao_estagios.estagios.repository.ObservacaoRepository;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** Observações do orientador (spec da Fase 4, §6). */
@Service
public class ObservacaoService {

    private final AcessoEstagio acesso;
    private final ObservacaoRepository observacaoRepository;
    private final RegistoDiarioRepository registoRepository;
    private final UsuarioAtual usuarioAtual;
    private final EstagiosProperties propriedades;
    private final Clock relogio;

    public ObservacaoService(AcessoEstagio acesso, ObservacaoRepository observacaoRepository,
                             RegistoDiarioRepository registoRepository, UsuarioAtual usuarioAtual,
                             EstagiosProperties propriedades, Clock relogio) {
        this.acesso = acesso;
        this.observacaoRepository = observacaoRepository;
        this.registoRepository = registoRepository;
        this.usuarioAtual = usuarioAtual;
        this.propriedades = propriedades;
        this.relogio = relogio;
    }

    /** O orientador atual, em qualquer estado do estágio (serve também o parecer final). */
    @Transactional
    public ObservacaoResponse criar(Long estagioId, ObservacaoRequest r, Authentication autor) {
        Estagio e = acesso.doOrientador(estagioId, autor);
        RegistoDiario registo = null;
        if (r.registoId() != null) {
            registo = registoRepository.findById(r.registoId())
                    .filter(x -> x.getEstagio().getId().equals(e.getId()))
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Registo não encontrado."));
        }
        Observacao o = new Observacao();
        o.setEstagio(e);
        o.setRegisto(registo);
        o.setAutor(usuarioAtual.usuario(autor));
        o.setTexto(r.texto().trim());
        o.setCriadoEm(Instant.now(relogio));
        return paraResponse(observacaoRepository.save(o));
    }

    @Transactional(readOnly = true)
    public List<ObservacaoResponse> listar(Long estagioId, Long registoId, Authentication autor) {
        Estagio e = acesso.paraLeitura(estagioId, autor);
        List<Observacao> todas = registoId == null
                ? observacaoRepository.findByEstagio_IdOrderByCriadoEmDesc(e.getId())
                : observacaoRepository.findByRegisto_IdOrderByCriadoEmDesc(registoId).stream()
                        .filter(o -> o.getEstagio().getId().equals(e.getId()))
                        .toList();
        return todas.stream().map(this::paraResponse).toList();
    }

    @Transactional
    public ObservacaoResponse editar(Long id, ObservacaoRequest r, Authentication autor) {
        Observacao o = doAutorNoPrazo(id, autor);
        o.setTexto(r.texto().trim());
        o.setEditadoEm(Instant.now(relogio));
        return paraResponse(observacaoRepository.save(o));
    }

    @Transactional
    public void apagar(Long id, Authentication autor) {
        observacaoRepository.delete(doAutorNoPrazo(id, autor));
    }

    private Observacao doAutorNoPrazo(Long id, Authentication autor) {
        Long autorId = usuarioAtual.id(autor);
        Observacao o = observacaoRepository.findById(id)
                .filter(x -> x.getAutor() != null && x.getAutor().getId().equals(autorId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Observação não encontrada."));
        if (!Instant.now(relogio).isBefore(podeAlterarAte(o))) {
            throw new RegraNegocioException("Só pode alterar as suas observações nas primeiras "
                    + propriedades.getPrazoEditarObservacaoHoras() + " horas.");
        }
        return o;
    }

    private Instant podeAlterarAte(Observacao o) {
        return o.getCriadoEm().plus(Duration.ofHours(propriedades.getPrazoEditarObservacaoHoras()));
    }

    private ObservacaoResponse paraResponse(Observacao o) {
        return new ObservacaoResponse(o.getId(), Ref.de(o.getAutor()),
                o.getRegisto() == null ? null : o.getRegisto().getId(), o.getTexto(), o.getCriadoEm(),
                o.getEditadoEm(), podeAlterarAte(o));
    }
}
