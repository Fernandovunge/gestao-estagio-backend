package com.insutec.gestao_estagios.notificacao.service;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.notificacao.dto.NotificacaoResponse;
import com.insutec.gestao_estagios.notificacao.entity.EstadoEmail;
import com.insutec.gestao_estagios.notificacao.entity.Notificacao;
import com.insutec.gestao_estagios.notificacao.repository.NotificacaoRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Grava os avisos de cada utilizador e entrega-os em tempo real depois do commit. */
@Service
public class NotificacaoService {

    static final int TAMANHO_MAXIMO = 50;

    private final NotificacaoRepository repositorio;
    private final UsuarioRepository usuarioRepository;
    private final CanalTempoReal canal;
    private final Clock relogio;

    public NotificacaoService(NotificacaoRepository repositorio, UsuarioRepository usuarioRepository,
                              CanalTempoReal canal, Clock relogio) {
        this.repositorio = repositorio;
        this.usuarioRepository = usuarioRepository;
        this.canal = canal;
        this.relogio = relogio;
    }

    /**
     * Cria os avisos. Quem fez a ação (autorId) não recebe; repetidos (destinatário, tipo, referência)
     * contam uma vez; uma conta desativada recebe o aviso, mas não o email.
     */
    @Transactional
    public void notificar(List<Aviso> avisos, Long autorId) {
        Instant agora = Instant.now(relogio);
        Set<List<Object>> vistos = new HashSet<>();
        List<Notificacao> criadas = new ArrayList<>();
        for (Aviso a : avisos) {
            if (a.destinatarioId() == null || Objects.equals(a.destinatarioId(), autorId)
                    || !vistos.add(chave(a))) {
                continue;
            }
            usuarioRepository.findById(a.destinatarioId()).ifPresent(u -> criadas.add(gravar(a, u, agora)));
        }
        depoisDoCommit(() -> criadas.forEach(n ->
                canal.enviar(n.getDestinatario().getId(), NotificacaoResponse.de(n))));
    }

    private static List<Object> chave(Aviso a) {
        return java.util.Arrays.asList(a.destinatarioId(), a.tipo(), a.referencia());
    }

    private Notificacao gravar(Aviso a, Usuario destinatario, Instant agora) {
        Notificacao n = new Notificacao();
        n.setDestinatario(destinatario);
        n.setTipo(a.tipo());
        n.setTitulo(a.titulo());
        n.setMensagem(a.mensagem());
        n.setLink(a.link());
        n.setReferencia(a.referencia());
        n.setCriadaEm(agora);
        if (a.email() && Boolean.TRUE.equals(destinatario.getContaAtiva())) {
            n.setEmailEstado(EstadoEmail.PENDENTE);
            n.setEmailProximaTentativa(agora);
        } else {
            n.setEmailEstado(EstadoEmail.NAO_APLICAVEL);
        }
        return repositorio.save(n);
    }

    private static void depoisDoCommit(Runnable tarefa) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    tarefa.run();
                }
            });
        } else {
            tarefa.run();
        }
    }

    @Transactional(readOnly = true)
    public Page<NotificacaoResponse> listar(Long usuarioId, boolean apenasNaoLidas, int pagina, int tamanho) {
        PageRequest p = PageRequest.of(Math.max(pagina, 0), Math.clamp(tamanho, 1, TAMANHO_MAXIMO));
        Page<Notificacao> resultado = apenasNaoLidas
                ? repositorio.findByDestinatario_IdAndLidaEmIsNullOrderByCriadaEmDescIdDesc(usuarioId, p)
                : repositorio.findByDestinatario_IdOrderByCriadaEmDescIdDesc(usuarioId, p);
        return resultado.map(NotificacaoResponse::de);
    }

    @Transactional(readOnly = true)
    public long contarNaoLidas(Long usuarioId) {
        return repositorio.countByDestinatario_IdAndLidaEmIsNull(usuarioId);
    }

    @Transactional
    public void marcarLida(Long usuarioId, Long id) {
        Notificacao n = repositorio.findByIdAndDestinatario_Id(id, usuarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Notificação não encontrada."));
        if (n.getLidaEm() == null) {
            n.setLidaEm(Instant.now(relogio));
        }
    }

    @Transactional
    public void marcarTodasLidas(Long usuarioId) {
        repositorio.marcarTodasLidas(usuarioId, Instant.now(relogio));
    }
}
