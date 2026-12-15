package com.insutec.gestao_estagios.identity.controller;

import com.insutec.gestao_estagios.identity.dto.AlteracaoSenhaRequest;
import com.insutec.gestao_estagios.identity.dto.LoginRequest;
import com.insutec.gestao_estagios.identity.dto.LoginResponse;
import com.insutec.gestao_estagios.identity.dto.RedefinirSenhaRequest;
import com.insutec.gestao_estagios.identity.service.AutenticacaoService;
import com.insutec.gestao_estagios.identity.service.RedefinicaoSenhaService;
import com.insutec.gestao_estagios.identity.dto.ConfirmarEmailRequest;
import com.insutec.gestao_estagios.identity.service.AlteracaoEmailService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AutenticacaoController {

    private final AutenticacaoService autenticacaoService;
    private final RedefinicaoSenhaService redefinicaoSenha;
    private final AlteracaoEmailService alteracaoEmail;

    public AutenticacaoController(
            AutenticacaoService autenticacaoService, RedefinicaoSenhaService redefinicaoSenha,
            AlteracaoEmailService alteracaoEmail) {
        this.autenticacaoService = autenticacaoService;
        this.alteracaoEmail = alteracaoEmail;
        this.redefinicaoSenha = redefinicaoSenha;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return autenticacaoService.autenticar(request);
    }

    @PostMapping("/alterar-senha")
    public LoginResponse alterarSenha(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody AlteracaoSenhaRequest request
    ){
        Long usuarioId = Long.valueOf(jwt.getSubject());

        return autenticacaoService.alterarSenha(
                usuarioId,
                request.senhaAtual(),
                request.novaSenha());
    }


    /** Público: o dono define a senha nova com o link recebido por email (uso único). */
    /** Página pública do link de confirmação do email novo (spec 2026-11-21). */
    @PostMapping("/confirmar-email")
    public org.springframework.http.ResponseEntity<Void> confirmarEmail(
            @jakarta.validation.Valid @RequestBody ConfirmarEmailRequest r) {
        alteracaoEmail.confirmar(r.token());
        return org.springframework.http.ResponseEntity.noContent().build();
    }

    @PostMapping("/redefinir-senha")
    public ResponseEntity<Void> redefinirSenha(@Valid @RequestBody RedefinirSenhaRequest request) {
        redefinicaoSenha.usar(request.token(), request.novaSenha());
        return ResponseEntity.noContent().build();
    }
}