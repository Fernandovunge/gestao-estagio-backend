package com.insutec.gestao_estagios.documentos.controller;

import com.insutec.gestao_estagios.documentos.dto.DocumentoPendenteResponse;
import com.insutec.gestao_estagios.documentos.dto.DocumentoResponse;
import com.insutec.gestao_estagios.documentos.dto.RejeitarDocumentoRequest;
import com.insutec.gestao_estagios.documentos.dto.ResultadoLoteResponse;
import com.insutec.gestao_estagios.documentos.dto.ValidarLoteRequest;
import com.insutec.gestao_estagios.documentos.service.ValidacaoDocumentoService;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/documentos")
public class ValidacaoDocumentoController {

    private final ValidacaoDocumentoService validacaoService;

    public ValidacaoDocumentoController(ValidacaoDocumentoService validacaoService) {
        this.validacaoService = validacaoService;
    }

    @GetMapping("/pendentes")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public Page<DocumentoPendenteResponse> pendentes(@RequestParam(required = false) Long tipoId,
                                                     @PageableDefault(size = 20) Pageable pageable,
                                                     Authentication autenticacao) {
        return validacaoService.pendentes(tipoId, pageable, autenticacao);
    }

    @PostMapping("/validar")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public ResultadoLoteResponse validar(@Valid @RequestBody ValidarLoteRequest request,
                                         Authentication autenticacao) {
        return validacaoService.validarLote(request, autenticacao);
    }

    @PostMapping("/{id}/rejeitar")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public DocumentoResponse rejeitar(@PathVariable Long id,
                                      @Valid @RequestBody RejeitarDocumentoRequest request,
                                      Authentication autenticacao) {
        return validacaoService.rejeitar(id, request, autenticacao);
    }

    @GetMapping("/{id}/ficheiro")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO', 'ORIENTADOR')")
    public ResponseEntity<Resource> descarregar(@PathVariable Long id, Authentication autenticacao) {
        return validacaoService.descarregar(id, autenticacao);
    }
}
