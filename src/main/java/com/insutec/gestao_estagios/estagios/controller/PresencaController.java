package com.insutec.gestao_estagios.estagios.controller;

import com.insutec.gestao_estagios.estagios.dto.MarcacaoRequest;
import com.insutec.gestao_estagios.estagios.dto.PresencaHojeResponse;
import com.insutec.gestao_estagios.estagios.dto.RegistoResponse;
import com.insutec.gestao_estagios.estagios.dto.SaidaManualRequest;
import com.insutec.gestao_estagios.estagios.dto.SaidaRequest;
import com.insutec.gestao_estagios.estagios.service.PresencaService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** "Cheguei" e "Saí" (spec da Fase 5, §2). */
@RestController
@RequestMapping("/api")
@PreAuthorize("hasRole('ESTUDANTE')")
public class PresencaController {

    private final PresencaService presenca;

    public PresencaController(PresencaService presenca) {
        this.presenca = presenca;
    }

    @GetMapping("/estagios/{id}/presenca/hoje")
    public PresencaHojeResponse hoje(@PathVariable Long id, Authentication autor) {
        return presenca.hoje(id, autor);
    }

    @PostMapping("/estagios/{id}/presenca/entrada")
    @ResponseStatus(HttpStatus.CREATED)
    public RegistoResponse entrada(@PathVariable Long id, @RequestBody(required = false) MarcacaoRequest pedido,
                                   Authentication autor) {
        return presenca.entrada(id, pedido, autor);
    }

    @PostMapping("/estagios/{id}/presenca/saida")
    public RegistoResponse saida(@PathVariable Long id, @Valid @RequestBody SaidaRequest pedido, Authentication autor) {
        return presenca.saida(id, pedido, autor);
    }

    @PutMapping("/registos/{id}/saida")
    public RegistoResponse saidaManual(@PathVariable Long id, @Valid @RequestBody SaidaManualRequest pedido,
                                       Authentication autor) {
        return presenca.saidaManual(id, pedido, autor);
    }
}
