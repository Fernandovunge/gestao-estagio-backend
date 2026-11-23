package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.eventos.AtividadeCorrecaoPedida;
import com.insutec.gestao_estagios.estagios.dto.PedirCorrecoesRequest;
import com.insutec.gestao_estagios.estagios.dto.AtividadeDetalheResponse;
import com.insutec.gestao_estagios.estagios.dto.AtividadePorValidarResponse;
import com.insutec.gestao_estagios.estagios.dto.DecisaoAtividadeRequest;
import com.insutec.gestao_estagios.estagios.dto.NovoPrazoRequest;
import com.insutec.gestao_estagios.estagios.dto.Ref;
import com.insutec.gestao_estagios.estagios.entity.Atividade;
import com.insutec.gestao_estagios.estagios.entity.DecisaoAtividade;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.SubmissaoAtividade;
import com.insutec.gestao_estagios.estagios.eventos.AtividadeDecidida;
import com.insutec.gestao_estagios.estagios.eventos.AtividadeNovoPrazo;
import com.insutec.gestao_estagios.estagios.repository.AtividadeRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

/**
 * Decisão do supervisor sobre uma entrega (Validar / Rejeitar) e novo prazo (spec 2026-11-15).
 * Num estágio externo o orientador faz o papel do supervisor.
 */
@Service
public class DecisaoAtividadeService {

    private final AtividadeRepository atividades;
    private final AcessoEstagio acesso;
    private final HistoricoAtividades historico;
    private final SubmissaoAtividadeService submissoes;
    private final UsuarioAtual usuarioAtual;
    private final ApplicationEventPublisher eventos;
    private final Clock relogio;

    public DecisaoAtividadeService(AtividadeRepository atividades, AcessoEstagio acesso, HistoricoAtividades historico,
                                   SubmissaoAtividadeService submissoes, UsuarioAtual usuarioAtual,
                                   ApplicationEventPublisher eventos, Clock relogio) {
        this.atividades = atividades;
        this.acesso = acesso;
        this.historico = historico;
        this.submissoes = submissoes;
        this.usuarioAtual = usuarioAtual;
        this.eventos = eventos;
        this.relogio = relogio;
    }

    @Transactional
    public AtividadeDetalheResponse validar(Long id, DecisaoAtividadeRequest r, Authentication autor) {
        String comentario = r == null || r.comentario() == null || r.comentario().isBlank() ? null : r.comentario().trim();
        return decidir(id, DecisaoAtividade.VALIDADA, comentario, autor);
    }

    @Transactional
    public AtividadeDetalheResponse rejeitar(Long id, DecisaoAtividadeRequest r, Authentication autor) {
        String comentario = r == null || r.comentario() == null ? "" : r.comentario().trim();
        if (comentario.length() < 5 || comentario.length() > 1000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indique o motivo da rejeição.");
        }
        return decidir(id, DecisaoAtividade.REJEITADA, comentario, autor);
    }

    @Transactional
    public AtividadeDetalheResponse novoPrazo(Long id, NovoPrazoRequest r, Authentication autor) {
        Atividade a = doAcompanhante(id, autor);
        if (a.getEstado() != EstadoAtividade.NAO_ENTREGUE && a.getEstado() != EstadoAtividade.REJEITADA) {
            throw new RegraNegocioException("Só é possível dar novo prazo a atividades não entregues ou rejeitadas.");
        }
        if (r.prazo().isBefore(LocalDate.now(relogio.withZone(RegrasVaga.LUANDA)))) {
            throw new RegraNegocioException("O prazo deve ser hoje ou depois.");
        }
        Usuario quem = usuarioAtual.usuario(autor);
        a.setPrazo(r.prazo());
        // Mudado à mão: o recálculo pelas horas (estágio interno) deixa de lhe mexer.
        a.setPrazoCalculado(false);
        // Volta a "Em execução" se o trabalho já tinha começado (decisão 6 da spec 2026-11-16).
        a.setEstado(a.getIniciadaEm() != null ? EstadoAtividade.EM_EXECUCAO : EstadoAtividade.POR_SUBMETER);
        a.setLembreteEnviado(false);
        historico.registar(a, "NOVO_PRAZO", quem, r.motivo().trim());
        eventos.publishEvent(new AtividadeNovoPrazo(a.getId(), quem.getId()));
        return submissoes.detalhe(a);
    }

    /** "Pedir correções": a entrega fica como estava; o estagiário envia uma nova versão até ao prazo. */
    @Transactional
    public AtividadeDetalheResponse pedirCorrecoes(Long id, PedirCorrecoesRequest r, Authentication autor) {
        String observacoes = r == null || r.observacoes() == null ? "" : r.observacoes().trim();
        if (observacoes.length() < 5) {
            throw new RegraNegocioException("Indique as observações da correção.");
        }
        Atividade a = doAcompanhante(id, autor);
        if (a.getEstado() != EstadoAtividade.SUBMETIDA) {
            throw new RegraNegocioException("Só é possível decidir atividades submetidas.");
        }
        LocalDate hoje = LocalDate.now(relogio.withZone(RegrasVaga.LUANDA));
        LocalDate prazo = r.prazo();
        if (prazo == null) {
            if (a.getPrazo().isBefore(hoje)) {
                throw new RegraNegocioException("Indique o prazo da correção.");
            }
            prazo = a.getPrazo();
        } else if (prazo.isBefore(hoje)) {
            throw new RegraNegocioException("O prazo da correção deve ser hoje ou depois.");
        }
        Usuario quem = usuarioAtual.usuario(autor);
        SubmissaoAtividade s = a.ultimaSubmissao();
        s.setDecisao(DecisaoAtividade.CORRECAO);
        s.setComentario(observacoes);
        s.setDecididaPor(quem);
        s.setDecididaEm(Instant.now(relogio));
        a.setEstado(EstadoAtividade.EM_CORRECAO);
        if (!prazo.equals(a.getPrazo())) {
            a.setLembreteEnviado(false);
            a.setPrazoCalculado(false);
        }
        a.setPrazo(prazo);
        historico.registar(a, "CORRECAO_PEDIDA", quem, observacoes);
        eventos.publishEvent(new AtividadeCorrecaoPedida(a.getId(), quem.getId()));
        return submissoes.detalhe(a);
    }

    /** Fila "Atividades por validar": a mais antiga primeiro. */
    @Transactional(readOnly = true)
    public List<AtividadePorValidarResponse> porValidar(Authentication autor) {
        Long eu = usuarioAtual.id(autor);
        List<Atividade> lista = UsuarioAtual.temPapel(autor, "SUPERVISOR")
                ? atividades.submetidasDoSupervisor(eu)
                : atividades.submetidasDoOrientador(eu);
        return lista.stream()
                .sorted(Comparator.comparing((Atividade a) -> a.ultimaSubmissao().getSubmetidaEm())
                        .thenComparing(Atividade::getId))
                .map(DecisaoAtividadeService::paraFila)
                .toList();
    }

    private AtividadeDetalheResponse decidir(Long id, DecisaoAtividade decisao, String comentario, Authentication autor) {
        Atividade a = doAcompanhante(id, autor);
        if (a.getEstado() != EstadoAtividade.SUBMETIDA) {
            throw new RegraNegocioException("Só é possível decidir atividades submetidas.");
        }
        Usuario quem = usuarioAtual.usuario(autor);
        SubmissaoAtividade s = a.ultimaSubmissao();
        s.setDecisao(decisao);
        s.setComentario(comentario);
        s.setDecididaPor(quem);
        s.setDecididaEm(Instant.now(relogio));
        a.setEstado(decisao == DecisaoAtividade.VALIDADA ? EstadoAtividade.VALIDADA : EstadoAtividade.REJEITADA);
        if (decisao == DecisaoAtividade.VALIDADA) {
            a.setConcluidaEm(s.getDecididaEm());
        }
        historico.registar(a, decisao.name(), quem, comentario);
        eventos.publishEvent(new AtividadeDecidida(a.getId(), quem.getId()));
        return submissoes.detalhe(a);
    }

    /** A atividade, se quem pede acompanha o estágio (404 com a mensagem da atividade) e não foi interrompido. */
    private Atividade doAcompanhante(Long id, Authentication autor) {
        Atividade a = atividades.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException(SubmissaoAtividadeService.NAO_ENCONTRADA));
        Estagio e;
        try {
            e = acesso.doAcompanhante(a.getEstagio().getId(), autor);
        } catch (RecursoNaoEncontradoException ex) {
            throw new RecursoNaoEncontradoException(SubmissaoAtividadeService.NAO_ENCONTRADA);
        }
        if (e.getEstado() == EstadoEstagio.INTERROMPIDO) {
            throw new RegraNegocioException("O estágio foi interrompido.");
        }
        return a;
    }

    private static AtividadePorValidarResponse paraFila(Atividade a) {
        Estagio e = a.getEstagio();
        var u = e.getEstudante().getUsuario();
        SubmissaoAtividade s = a.ultimaSubmissao();
        return new AtividadePorValidarResponse(a.getId(), e.getId(),
                new Ref(e.getEstudante().getId(), u == null ? null : u.getNomeCompleto()),
                e.getEstudante().getNumeroEstudante(), a.getTitulo(), a.getDescricao(), a.getPrazo(),
                s.getSubmetidaEm(), s.getAnexos().size());
    }
}
