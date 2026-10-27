package com.insutec.gestao_estagios.candidaturas.controller;

import com.insutec.gestao_estagios.candidaturas.dto.CandidatarRequest;
import com.insutec.gestao_estagios.candidaturas.dto.CandidaturaResponse;
import com.insutec.gestao_estagios.candidaturas.service.CandidaturaService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class CandidaturaController {

    private final CandidaturaService candidaturaService;

    public CandidaturaController(CandidaturaService candidaturaService) {
        this.candidaturaService = candidaturaService;
    }

    @PostMapping("/vagas/{vagaId}/candidaturas")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ESTUDANTE')")
    public CandidaturaResponse candidatar(@PathVariable Long vagaId,
                                          @Valid @RequestBody(required = false) CandidatarRequest request,
                                          Authentication autenticacao) {
        return candidaturaService.candidatar(vagaId,
                request == null ? new CandidatarRequest(null) : request, autenticacao);
    }
}
