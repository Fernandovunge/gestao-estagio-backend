package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.dto.PedidoFilaResponse;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.estagios.dto.EstagioResponse;
import com.insutec.gestao_estagios.estagios.dto.MotivoRequest;
import com.insutec.gestao_estagios.estagios.dto.PedidoInterrupcaoResponse;
import com.insutec.gestao_estagios.estagios.dto.RespostaRequest;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.EstadoPedido;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.EventoEstagio;
import com.insutec.gestao_estagios.estagios.entity.OrigemEstagio;
import com.insutec.gestao_estagios.estagios.entity.PedidoInterrupcao;
import com.insutec.gestao_estagios.estagios.repository.PedidoInterrupcaoRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Interrupção pela coordenação e pedidos do estudante ou da empresa (spec da Fase 4, §2). */
@Service
public class InterrupcaoService {

    static final String TERMINOU = "O estágio já terminou.";
    static final String PEDIDO_ABERTO = "Já existe um pedido de interrupção aberto para este estágio.";

    private final AcessoEstagio acesso;
    private final PedidoInterrupcaoRepository pedidoRepository;
    private final HistoricoEstagios historico;
    private final ConsultaEstagioService consulta;
    private final UsuarioAtual usuarioAtual;
    private final ContaService contaService;
    private final Clock relogio;

    public InterrupcaoService(AcessoEstagio acesso, PedidoInterrupcaoRepository pedidoRepository,
                              HistoricoEstagios historico, ConsultaEstagioService consulta,
                              UsuarioAtual usuarioAtual, ContaService contaService, Clock relogio) {
        this.acesso = acesso;
        this.pedidoRepository = pedidoRepository;
        this.historico = historico;
        this.consulta = consulta;
        this.usuarioAtual = usuarioAtual;
        this.contaService = contaService;
        this.relogio = relogio;
    }

    /** Coordenação, por iniciativa própria. Um pedido aberto fica aceite. */
    @Transactional
    public EstagioResponse interromper(Long id, MotivoRequest r, Authentication autor) {
        Estagio e = acesso.daCoordenacao(id, autor);
        exigirAtivo(e);
        Usuario coordenacao = usuarioAtual.usuario(autor);
        pedidoRepository.findByEstagio_IdAndEstado(e.getId(), EstadoPedido.ABERTO)
                .ifPresent(p -> responder(p, EstadoPedido.ACEITE, "Interrompido pela coordenação.", coordenacao));
        interromper(e, r.motivo(), coordenacao);
        return consulta.paraResponse(e, autor);
    }

    @Transactional
    public PedidoInterrupcaoResponse pedir(Long id, MotivoRequest r, Authentication autor) {
        Estagio e = acesso.doEstudanteOuEmpresa(id, autor);
        exigirAtivo(e);
        if (pedidoRepository.findByEstagio_IdAndEstado(e.getId(), EstadoPedido.ABERTO).isPresent()) {
            throw new RecursoDuplicadoException(PEDIDO_ABERTO);
        }
        OrigemEstagio origem = acesso.ehEstudante(e, autor) ? OrigemEstagio.ESTUDANTE : OrigemEstagio.EMPRESA;
        Usuario quem = usuarioAtual.usuario(autor);

        PedidoInterrupcao p = new PedidoInterrupcao();
        p.setEstagio(e);
        p.setPedidoPor(quem);
        p.setOrigem(origem);
        p.setMotivo(r.motivo().trim());
        p.setEstado(EstadoPedido.ABERTO);
        p.setCriadoEm(Instant.now(relogio));
        try {
            p = pedidoRepository.saveAndFlush(p);
        } catch (DataIntegrityViolationException ex) {
            // Dois pedidos ao mesmo tempo: o índice único parcial trava o segundo.
            throw new RecursoDuplicadoException(PEDIDO_ABERTO);
        }
        historico.registar(e, EventoEstagio.PEDIDO_INTERRUPCAO, origem, quem, p.getMotivo());
        return PedidoInterrupcaoResponse.de(p);
    }

    @Transactional(readOnly = true)
    public List<PedidoInterrupcaoResponse> pedidos(Long id, Authentication autor) {
        Estagio e = acesso.paraLeitura(id, autor);
        return pedidoRepository.findByEstagio_IdOrderByCriadoEmDesc(e.getId()).stream()
                .map(PedidoInterrupcaoResponse::de)
                .toList();
    }

    /** Coordenação: o estágio fica interrompido com o motivo do pedido. Resposta opcional. */
    @Transactional
    public PedidoInterrupcaoResponse aceitar(Long pedidoId, RespostaRequest r, Authentication autor) {
        PedidoInterrupcao p = pedidoParaResponder(pedidoId, autor);
        Estagio e = p.getEstagio();
        exigirAtivo(e);
        Usuario coordenacao = usuarioAtual.usuario(autor);
        responder(p, EstadoPedido.ACEITE, r == null ? null : r.resposta().trim(), coordenacao);
        interromper(e, p.getMotivo(), coordenacao);
        return PedidoInterrupcaoResponse.de(p);
    }

    @Transactional
    public PedidoInterrupcaoResponse recusar(Long pedidoId, RespostaRequest r, Authentication autor) {
        PedidoInterrupcao p = pedidoParaResponder(pedidoId, autor);
        Usuario coordenacao = usuarioAtual.usuario(autor);
        responder(p, EstadoPedido.RECUSADO, r.resposta().trim(), coordenacao);
        historico.registar(p.getEstagio(), EventoEstagio.PEDIDO_RECUSADO, OrigemEstagio.COORDENACAO, coordenacao,
                p.getResposta());
        return PedidoInterrupcaoResponse.de(p);
    }

    /** O pedido tem de ser de um estágio da instituição de quem responde; senão 404. */
    private PedidoInterrupcao pedidoParaResponder(Long pedidoId, Authentication autor) {
        PedidoInterrupcao p = pedidoRepository.findById(pedidoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Pedido não encontrado."));
        try {
            acesso.daCoordenacao(p.getEstagio().getId(), autor);
        } catch (RecursoNaoEncontradoException ex) {
            throw new RecursoNaoEncontradoException("Pedido não encontrado.");
        }
        if (p.getEstado() != EstadoPedido.ABERTO) {
            throw new RegraNegocioException("Este pedido já foi respondido.");
        }
        return p;
    }

    private void responder(PedidoInterrupcao p, EstadoPedido estado, String resposta, Usuario quem) {
        p.setEstado(estado);
        p.setResposta(resposta);
        p.setRespondidoPor(quem);
        p.setRespondidoEm(Instant.now(relogio));
        pedidoRepository.save(p);
    }

    private void interromper(Estagio e, String motivo, Usuario coordenacao) {
        e.setEstado(EstadoEstagio.INTERROMPIDO);
        e.setInterrompidoEm(LocalDate.now(relogio.withZone(RegrasVaga.LUANDA)));
        e.setMotivoInterrupcao(motivo.trim());
        historico.registar(e, EventoEstagio.INTERROMPIDO, OrigemEstagio.COORDENACAO, coordenacao, e.getMotivoInterrupcao());
    }

    private static void exigirAtivo(Estagio e) {
        if (e.getEstado().finalizado()) {
            throw new RegraNegocioException(TERMINOU);
        }
    }

    /** Fila da coordenação: os pedidos dos estudantes da instituição (sem estado: todos), do mais antigo primeiro. */
    @Transactional(readOnly = true)
    public List<PedidoFilaResponse> fila(EstadoPedido estado, Authentication autor) {
        Long instituicao = contaService.instituicaoDoAutor(autor).getId();
        List<PedidoInterrupcao> lista = estado == null
                ? pedidoRepository.findByEstagio_Estudante_Instituicao_IdOrderByCriadoEm(instituicao)
                : pedidoRepository.findByEstagio_Estudante_Instituicao_IdAndEstadoOrderByCriadoEm(instituicao, estado);
        return lista.stream().map(PedidoFilaResponse::de).toList();
    }
}
