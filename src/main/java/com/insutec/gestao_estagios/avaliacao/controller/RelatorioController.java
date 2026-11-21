package com.insutec.gestao_estagios.avaliacao.controller;

import com.insutec.gestao_estagios.avaliacao.dto.ComentarioRequest;
import com.insutec.gestao_estagios.avaliacao.dto.DevolucaoRequest;
import com.insutec.gestao_estagios.avaliacao.dto.RelatorioResponse;
import com.insutec.gestao_estagios.avaliacao.entity.TipoRelatorio;
import com.insutec.gestao_estagios.avaliacao.service.RelatorioService;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** Relatórios do estágio (spec Fase 5, §6). */
@RestController
@RequestMapping("/api/estagios/{id}/avaliacao")
public class RelatorioController {

    static final String LEITORES = "hasAnyRole('ESTUDANTE','EMPRESA','SUPERVISOR','ORIENTADOR','INSTITUICAO','ADMIN')";

    private final RelatorioService relatorios;

    public RelatorioController(RelatorioService relatorios) {
        this.relatorios = relatorios;
    }

    @PostMapping(value = "/relatorio-final", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ESTUDANTE')")
    public RelatorioResponse entregarFinal(@PathVariable Long id, @RequestPart("ficheiro") MultipartFile ficheiro,
                                           Authentication autor) {
        return relatorios.entregarFinal(id, ficheiro, autor);
    }

    @PostMapping("/relatorio-final/devolver")
    @PreAuthorize("hasRole('ORIENTADOR')")
    public RelatorioResponse devolverFinal(@PathVariable Long id, @Valid @RequestBody DevolucaoRequest pedido,
                                           Authentication autor) {
        return relatorios.devolver(id, pedido, autor);
    }

    @GetMapping("/relatorio-final/ficheiro")
    @PreAuthorize(LEITORES)
    public ResponseEntity<Resource> descarregarFinal(@PathVariable Long id, Authentication autor) {
        return relatorios.descarregar(id, TipoRelatorio.FINAL, autor);
    }

    @PostMapping(value = "/relatorio-intercalar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ESTUDANTE')")
    public RelatorioResponse entregarIntercalar(@PathVariable Long id, @RequestPart("ficheiro") MultipartFile ficheiro,
                                                Authentication autor) {
        return relatorios.entregarIntercalar(id, ficheiro, autor);
    }

    @GetMapping("/relatorio-intercalar/ficheiro")
    @PreAuthorize(LEITORES)
    public ResponseEntity<Resource> descarregarIntercalar(@PathVariable Long id, Authentication autor) {
        return relatorios.descarregar(id, TipoRelatorio.INTERCALAR, autor);
    }

    @PostMapping("/relatorio-intercalar/comentario")
    @PreAuthorize("hasRole('ORIENTADOR')")
    public RelatorioResponse comentarIntercalar(@PathVariable Long id, @Valid @RequestBody ComentarioRequest pedido,
                                                Authentication autor) {
        return relatorios.comentarIntercalar(id, pedido, autor);
    }
}
