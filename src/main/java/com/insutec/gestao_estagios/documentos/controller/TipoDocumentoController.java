package com.insutec.gestao_estagios.documentos.controller;

import com.insutec.gestao_estagios.documentos.dto.TipoDocumentoRequest;
import com.insutec.gestao_estagios.documentos.dto.TipoDocumentoResponse;
import com.insutec.gestao_estagios.documentos.service.TipoDocumentoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/tipos-documento")
public class TipoDocumentoController {

    private final TipoDocumentoService tipoService;

    public TipoDocumentoController(TipoDocumentoService tipoService) {
        this.tipoService = tipoService;
    }

    @GetMapping
    public List<TipoDocumentoResponse> listar(Authentication autenticacao) {
        return tipoService.listar(autenticacao);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public TipoDocumentoResponse criar(@Valid @RequestBody TipoDocumentoRequest request,
                                       Authentication autenticacao) {
        return tipoService.criar(request, autenticacao);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public TipoDocumentoResponse atualizar(@PathVariable Long id,
                                           @Valid @RequestBody TipoDocumentoRequest request,
                                           Authentication autenticacao) {
        return tipoService.atualizar(id, request, autenticacao);
    }

    @PatchMapping("/{id}/ativar")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public TipoDocumentoResponse ativar(@PathVariable Long id, Authentication autenticacao) {
        return tipoService.definirAtivo(id, true, autenticacao);
    }

    @PatchMapping("/{id}/desativar")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public TipoDocumentoResponse desativar(@PathVariable Long id, Authentication autenticacao) {
        return tipoService.definirAtivo(id, false, autenticacao);
    }
}
