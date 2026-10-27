package com.insutec.gestao_estagios.candidaturas.controller;

import com.insutec.gestao_estagios.candidaturas.dto.AprovarRequest;
import com.insutec.gestao_estagios.candidaturas.dto.CandidatarRequest;
import com.insutec.gestao_estagios.candidaturas.dto.CandidaturaResponse;
import com.insutec.gestao_estagios.candidaturas.dto.DecisaoRequest;
import com.insutec.gestao_estagios.candidaturas.dto.EntrevistaRequest;
import com.insutec.gestao_estagios.candidaturas.service.CandidaturaService;
import com.insutec.gestao_estagios.candidaturas.service.SelecaoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class CandidaturaController {

    private final CandidaturaService candidaturaService;
    private final SelecaoService selecaoService;

    public CandidaturaController(CandidaturaService candidaturaService, SelecaoService selecaoService) {
        this.candidaturaService = candidaturaService;
        this.selecaoService = selecaoService;
    }

    // ---------- estudante ----------

    @PostMapping("/candidaturas/{id}/confirmar")
    @PreAuthorize("hasRole('ESTUDANTE')")
    public CandidaturaResponse confirmar(@PathVariable Long id, Authentication autenticacao) {
        return candidaturaService.confirmar(id, autenticacao);
    }

    @PostMapping("/candidaturas/{id}/recusar")
    @PreAuthorize("hasRole('ESTUDANTE')")
    public CandidaturaResponse recusar(@PathVariable Long id, Authentication autenticacao) {
        return candidaturaService.recusar(id, autenticacao);
    }

    @PostMapping("/candidaturas/{id}/desistir")
    @PreAuthorize("hasRole('ESTUDANTE')")
    public CandidaturaResponse desistir(@PathVariable Long id, Authentication autenticacao) {
        return candidaturaService.desistir(id, autenticacao);
    }

    // ---------- empresa ----------

    /** Marca ou reagenda a entrevista. */
    @PutMapping("/candidaturas/{id}/entrevista")
    @PreAuthorize("hasRole('EMPRESA')")
    public CandidaturaResponse marcarEntrevista(@PathVariable Long id,
                                                @Valid @RequestBody EntrevistaRequest request,
                                                Authentication autenticacao) {
        return selecaoService.marcarEntrevista(id, request, autenticacao);
    }

    @PostMapping("/candidaturas/{id}/nao-selecionar")
    @PreAuthorize("hasRole('EMPRESA')")
    public CandidaturaResponse naoSelecionar(@PathVariable Long id,
                                             @Valid @RequestBody(required = false) DecisaoRequest request,
                                             Authentication autenticacao) {
        return selecaoService.naoSelecionar(id, request, autenticacao);
    }

    /** Aprova com prazo de resposta (opcional; por omissão 5 dias). */
    @PostMapping("/candidaturas/{id}/aprovar")
    @PreAuthorize("hasRole('EMPRESA')")
    public CandidaturaResponse aprovar(@PathVariable Long id,
                                       @Valid @RequestBody(required = false) AprovarRequest request,
                                       Authentication autenticacao) {
        return selecaoService.aprovar(id, request, autenticacao);
    }

    @PostMapping("/candidaturas/{id}/reprovar")
    @PreAuthorize("hasRole('EMPRESA')")
    public CandidaturaResponse reprovar(@PathVariable Long id,
                                        @Valid @RequestBody(required = false) DecisaoRequest request,
                                        Authentication autenticacao) {
        return selecaoService.reprovar(id, request, autenticacao);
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
