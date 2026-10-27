package com.insutec.gestao_estagios.identity.controller;

import com.insutec.gestao_estagios.identity.dto.AlteracaoSenhaRequest;
import com.insutec.gestao_estagios.identity.dto.AtivarContaRequest;
import com.insutec.gestao_estagios.identity.dto.LoginRequest;
import com.insutec.gestao_estagios.identity.dto.LoginResponse;
import com.insutec.gestao_estagios.identity.service.AutenticacaoService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AutenticacaoController {

    private final AutenticacaoService autenticacaoService;


    public AutenticacaoController(
            AutenticacaoService autenticacaoService) {
        this.autenticacaoService = autenticacaoService;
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

}