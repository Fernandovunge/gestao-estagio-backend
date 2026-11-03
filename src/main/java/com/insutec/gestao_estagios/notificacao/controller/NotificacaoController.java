package com.insutec.gestao_estagios.notificacao.controller;

import com.insutec.gestao_estagios.notificacao.dto.ContagemResponse;
import com.insutec.gestao_estagios.notificacao.dto.NotificacaoResponse;
import com.insutec.gestao_estagios.notificacao.service.CanalTempoReal;
import com.insutec.gestao_estagios.notificacao.service.NotificacaoService;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Avisos do utilizador autenticado (qualquer papel). */
@RestController
@RequestMapping("/api/notificacoes")
@PreAuthorize("isAuthenticated()")
public class NotificacaoController {

    private final NotificacaoService servico;
    private final CanalTempoReal canal;
    private final UsuarioAtual usuarioAtual;

    public NotificacaoController(NotificacaoService servico, CanalTempoReal canal, UsuarioAtual usuarioAtual) {
        this.servico = servico;
        this.canal = canal;
        this.usuarioAtual = usuarioAtual;
    }

    /** Ligação em tempo real: eventos contagem, notificacao e ping. O token vai no cabeçalho, nunca no URL. */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(Authentication autenticacao) {
        Long id = usuarioAtual.id(autenticacao);
        return canal.ligar(id, servico.contarNaoLidas(id));
    }

    @GetMapping
    public Page<NotificacaoResponse> listar(@RequestParam(defaultValue = "false") boolean apenasNaoLidas,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size,
                                            Authentication autenticacao) {
        return servico.listar(usuarioAtual.id(autenticacao), apenasNaoLidas, page, size);
    }

    @GetMapping("/contagem")
    public ContagemResponse contagem(Authentication autenticacao) {
        return new ContagemResponse(servico.contarNaoLidas(usuarioAtual.id(autenticacao)));
    }

    @PatchMapping("/{id}/lida")
    public ResponseEntity<Void> marcarLida(@PathVariable Long id, Authentication autenticacao) {
        servico.marcarLida(usuarioAtual.id(autenticacao), id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/lidas")
    public ResponseEntity<Void> marcarTodasLidas(Authentication autenticacao) {
        servico.marcarTodasLidas(usuarioAtual.id(autenticacao));
        return ResponseEntity.noContent().build();
    }
}
