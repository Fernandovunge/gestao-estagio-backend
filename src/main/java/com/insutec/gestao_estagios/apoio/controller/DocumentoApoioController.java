package com.insutec.gestao_estagios.apoio.controller;

import com.insutec.gestao_estagios.apoio.dto.DocumentoApoioRequest;
import com.insutec.gestao_estagios.apoio.dto.DocumentoApoioResponse;
import com.insutec.gestao_estagios.apoio.service.DocumentoApoioService;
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

/** Documentos de apoio (spec 2026-11-01, Parte 1). */
@RestController
@RequestMapping("/api/documentos-apoio")
public class DocumentoApoioController {

    private final DocumentoApoioService servico;

    public DocumentoApoioController(DocumentoApoioService servico) {
        this.servico = servico;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('INSTITUICAO','ADMIN')")
    public List<DocumentoApoioResponse> listar(Authentication autor) {
        return servico.listarTodos(autor);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('INSTITUICAO','ADMIN')")
    public DocumentoApoioResponse publicar(@Valid @RequestPart("dados") DocumentoApoioRequest dados,
                                           @RequestPart("ficheiro") MultipartFile ficheiro, Authentication autor) {
        return servico.publicar(dados, ficheiro, autor);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('INSTITUICAO','ADMIN')")
    public DocumentoApoioResponse editar(@PathVariable Long id, @Valid @RequestBody DocumentoApoioRequest dados,
                                         Authentication autor) {
        return servico.editar(id, dados, autor);
    }

    @PostMapping(value = "/{id}/ficheiro", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('INSTITUICAO','ADMIN')")
    public DocumentoApoioResponse substituir(@PathVariable Long id, @RequestPart("ficheiro") MultipartFile ficheiro,
                                             Authentication autor) {
        return servico.substituirFicheiro(id, ficheiro, autor);
    }

    @PatchMapping("/{id}/retirar")
    @PreAuthorize("hasAnyRole('INSTITUICAO','ADMIN')")
    public DocumentoApoioResponse retirar(@PathVariable Long id, Authentication autor) {
        return servico.retirar(id, autor);
    }

    @PatchMapping("/{id}/repor")
    @PreAuthorize("hasAnyRole('INSTITUICAO','ADMIN')")
    public DocumentoApoioResponse repor(@PathVariable Long id, Authentication autor) {
        return servico.repor(id, autor);
    }

    @GetMapping("/para-mim")
    @PreAuthorize("hasAnyRole('ESTUDANTE','ORIENTADOR','SUPERVISOR')")
    public List<DocumentoApoioResponse> paraMim(Authentication autor) {
        return servico.paraMim(autor);
    }

    @GetMapping("/{id}/ficheiro")
    @PreAuthorize("hasAnyRole('INSTITUICAO','ADMIN','ESTUDANTE','ORIENTADOR','SUPERVISOR')")
    public ResponseEntity<Resource> ficheiro(@PathVariable Long id, Authentication autor) {
        return servico.ficheiro(id, autor);
    }
}
