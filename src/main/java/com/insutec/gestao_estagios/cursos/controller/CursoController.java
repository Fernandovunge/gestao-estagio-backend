package com.insutec.gestao_estagios.cursos.controller;

import com.insutec.gestao_estagios.cursos.dto.CursoRequest;
import com.insutec.gestao_estagios.cursos.dto.CursoResponse;
import com.insutec.gestao_estagios.cursos.service.CursoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/cursos")
public class CursoController {

    private final CursoService cursoService;

    public CursoController(CursoService cursoService) {
        this.cursoService = cursoService;
    }

    @GetMapping
    public List<CursoResponse> listar(@RequestParam(defaultValue = "false") boolean todos, Authentication autenticacao) {
        return cursoService.listar(autenticacao, todos);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public CursoResponse criar(@Valid @RequestBody CursoRequest request, Authentication autenticacao) {
        return cursoService.criar(request, autenticacao);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public CursoResponse atualizar(@PathVariable Long id,
                                   @Valid @RequestBody CursoRequest request,
                                   Authentication autenticacao) {
        return cursoService.atualizar(id, request, autenticacao);
    }

    @PatchMapping("/{id}/ativar")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public CursoResponse ativar(@PathVariable Long id, Authentication autenticacao) {
        return cursoService.definirAtivo(id, true, autenticacao);
    }

    @PatchMapping("/{id}/desativar")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public CursoResponse desativar(@PathVariable Long id, Authentication autenticacao) {
        return cursoService.definirAtivo(id, false, autenticacao);
    }
}
