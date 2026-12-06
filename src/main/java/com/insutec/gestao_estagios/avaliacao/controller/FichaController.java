package com.insutec.gestao_estagios.avaliacao.controller;

import com.insutec.gestao_estagios.avaliacao.dto.FichaRequest;
import com.insutec.gestao_estagios.avaliacao.dto.FichaResponse;
import com.insutec.gestao_estagios.avaliacao.service.FichaService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** Ficha oficial de avaliação pela empresa (spec Fase 5, §5). */
@RestController
@RequestMapping("/api/estagios/{id}/avaliacao/ficha")
public class FichaController {

    private final FichaService fichas;

    public FichaController(FichaService fichas) {
        this.fichas = fichas;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ESTUDANTE','EMPRESA','SUPERVISOR','ORIENTADOR','INSTITUICAO','ADMIN','COORDENADOR_CURSO')")
    public FichaResponse obter(@PathVariable Long id, Authentication autor) {
        return fichas.obter(id, autor);
    }

    @PutMapping
    @PreAuthorize("hasAnyRole('SUPERVISOR','ORIENTADOR')")
    public FichaResponse guardar(@PathVariable Long id, @Valid @RequestBody FichaRequest pedido, Authentication autor) {
        return fichas.guardar(id, pedido, autor);
    }

    /** Estágio externo: o estudante envia a ficha assinada e carimbada pela empresa (PDF). */
    @PostMapping(value = "/ficheiro", consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ESTUDANTE')")
    public FichaResponse enviarFicheiro(@PathVariable Long id,
                                        @RequestPart("ficheiro") org.springframework.web.multipart.MultipartFile ficheiro,
                                        Authentication autor) {
        return fichas.enviarFicheiro(id, ficheiro, autor);
    }

    @GetMapping("/ficheiro")
    @PreAuthorize("hasAnyRole('ESTUDANTE','ORIENTADOR','INSTITUICAO','ADMIN','COORDENADOR_CURSO')")
    public org.springframework.http.ResponseEntity<org.springframework.core.io.Resource> ficheiro(@PathVariable Long id,
                                                                                                 Authentication autor) {
        return fichas.ficheiro(id, autor);
    }

    @PostMapping("/submeter")
    @PreAuthorize("hasAnyRole('SUPERVISOR','ORIENTADOR')")
    public FichaResponse submeter(@PathVariable Long id, Authentication autor) {
        return fichas.submeter(id, autor);
    }
}
