package com.insutec.gestao_estagios.seguranca.acessos;

import com.insutec.gestao_estagios.seguranca.bloqueio.BloqueioAtivo;
import com.insutec.gestao_estagios.seguranca.bloqueio.ProtecaoLogin;
import java.util.List;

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
    private final ProtecaoLogin protecaoLogin;

    public SegurancaController(RegistoAcessosService registoAcessos, ProtecaoLogin protecaoLogin) {
        this.registoAcessos = registoAcessos;
        this.protecaoLogin = protecaoLogin;
    }

    /** Bloqueios por falhas de login em curso, os que terminam mais tarde primeiro. */
    @GetMapping("/bloqueios")
    @PreAuthorize("hasRole('ADMIN')")
    public List<BloqueioAtivo> bloqueios() {
        return protecaoLogin.bloqueiosEmCurso();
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
