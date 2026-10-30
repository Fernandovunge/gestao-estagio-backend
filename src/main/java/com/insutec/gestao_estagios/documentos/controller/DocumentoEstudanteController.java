package com.insutec.gestao_estagios.documentos.controller;

import com.insutec.gestao_estagios.documentos.dto.ConfirmarRequest;
import com.insutec.gestao_estagios.documentos.dto.DocumentoResponse;
import com.insutec.gestao_estagios.documentos.dto.DocumentoSituacaoResponse;
import com.insutec.gestao_estagios.documentos.dto.RelatarRequest;
import com.insutec.gestao_estagios.documentos.service.DocumentoEstudanteService;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/estudantes")
public class DocumentoEstudanteController {

    private final DocumentoEstudanteService documentoService;

    public DocumentoEstudanteController(DocumentoEstudanteService documentoService) {
        this.documentoService = documentoService;
    }

    @GetMapping("/me/documentos")
    @PreAuthorize("hasRole('ESTUDANTE')")
    public List<DocumentoSituacaoResponse> listarMeus(Authentication autenticacao) {
        return documentoService.listarMeus(autenticacao);
    }

    /** Envia ou substitui o PDF de um tipo. Campo multipart: "ficheiro". */
    @PostMapping(value = "/me/documentos/{tipoId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ESTUDANTE')")
    public DocumentoResponse enviar(@PathVariable Long tipoId,
                                    @RequestParam("ficheiro") MultipartFile ficheiro,
                                    Authentication autenticacao) {
        return documentoService.enviar(autenticacao, tipoId, ficheiro);
    }

    @PostMapping("/me/documentos/{tipoId}/confirmar")
    @PreAuthorize("hasRole('ESTUDANTE')")
    public DocumentoResponse confirmar(@PathVariable Long tipoId, @Valid @RequestBody ConfirmarRequest request,
                                       Authentication autenticacao) {
        return documentoService.confirmar(autenticacao, tipoId, request.ficheiroId());
    }

    @PostMapping("/me/documentos/{tipoId}/relatar")
    @PreAuthorize("hasRole('ESTUDANTE')")
    public DocumentoResponse relatar(@PathVariable Long tipoId, @Valid @RequestBody RelatarRequest request,
                                     Authentication autenticacao) {
        return documentoService.relatar(autenticacao, tipoId, request.ficheiroId(), request.mensagem());
    }

    @DeleteMapping("/me/documentos/{tipoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ESTUDANTE')")
    public void apagar(@PathVariable Long tipoId, Authentication autenticacao) {
        documentoService.apagar(autenticacao, tipoId);
    }

    @GetMapping("/me/documentos/{tipoId}/ficheiro")
    @PreAuthorize("hasRole('ESTUDANTE')")
    public ResponseEntity<Resource> descarregar(@PathVariable Long tipoId, Authentication autenticacao) {
        return documentoService.descarregarMeu(autenticacao, tipoId);
    }

    @GetMapping("/{id}/documentos")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO', 'ORIENTADOR')")
    public List<DocumentoSituacaoResponse> listarDoEstudante(@PathVariable Long id) {
        return documentoService.listarDoEstudante(id);
    }
}
