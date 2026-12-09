package com.insutec.gestao_estagios.cartas.controller;

import com.insutec.gestao_estagios.cartas.dto.CartaConfiguracaoRequest;
import com.insutec.gestao_estagios.cartas.dto.CartaConfiguracaoResponse;
import com.insutec.gestao_estagios.cartas.service.CartaConfiguracaoService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** A configuração da carta de estágio: texto, carimbo, logótipo e pré-visualização (Coordenação de Estágios). */
@RestController
@RequestMapping("/api/cartas/configuracao")
@PreAuthorize("hasRole('INSTITUICAO')")
public class CartaConfiguracaoController {

    private final CartaConfiguracaoService servico;

    public CartaConfiguracaoController(CartaConfiguracaoService servico) {
        this.servico = servico;
    }

    @GetMapping
    public CartaConfiguracaoResponse obter(Authentication autor) {
        return servico.obter(autor);
    }

    @PutMapping
    public CartaConfiguracaoResponse gravar(@Valid @RequestBody CartaConfiguracaoRequest r, Authentication autor) {
        return servico.gravarTexto(r.texto(), autor);
    }

    @PutMapping(value = "/carimbo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CartaConfiguracaoResponse carimbo(@RequestParam("ficheiro") MultipartFile ficheiro, Authentication autor) {
        return servico.guardarCarimbo(ficheiro, autor);
    }

    @PutMapping(value = "/logotipo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CartaConfiguracaoResponse logotipo(@RequestParam("ficheiro") MultipartFile ficheiro, Authentication autor) {
        return servico.guardarLogotipo(ficheiro, autor);
    }

    /** O carimbo carregado, para a folha do modelo; 404 se ainda não há. */
    @GetMapping("/carimbo")
    public ResponseEntity<byte[]> verCarimbo(Authentication autor) {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(servico.imagem("carimbo", autor));
    }

    /** O logótipo carregado, para a folha do modelo; 404 se ainda não há. */
    @GetMapping("/logotipo")
    public ResponseEntity<byte[]> verLogotipo(Authentication autor) {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(servico.imagem("logotipo", autor));
    }

    @GetMapping("/pre-visualizacao")
    public ResponseEntity<byte[]> preVisualizacao(Authentication autor) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).body(servico.preVisualizacao(autor));
    }
}
