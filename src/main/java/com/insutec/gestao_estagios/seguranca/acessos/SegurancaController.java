package com.insutec.gestao_estagios.seguranca.acessos;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;

/** Registo de acessos (login, senhas), só para o ADMIN. */
@RestController
@RequestMapping("/api/seguranca")
public class SegurancaController {

    private final RegistoAcessosService registoAcessos;

    public SegurancaController(RegistoAcessosService registoAcessos) {
        this.registoAcessos = registoAcessos;
    }

    @GetMapping("/acessos")
    @PreAuthorize("hasRole('ADMIN')")
    public Page<RegistoAcessoResponse> acessos(
            @RequestParam(required = false) Long usuarioId,
            @RequestParam(required = false) String identificador,
            @RequestParam(required = false) EventoAcesso evento,
            @RequestParam(required = false) String ip,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime ate,
            Pageable pageable) {
        return registoAcessos.pesquisar(usuarioId, identificador, evento, ip,
                desde == null ? null : desde.toInstant(),
                ate == null ? null : ate.toInstant(),
                pageable);
    }
}
