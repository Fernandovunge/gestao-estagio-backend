package com.insutec.gestao_estagios.instituicao.controller;

import com.insutec.gestao_estagios.instituicao.dto.IdentidadeInstituicao;
import com.insutec.gestao_estagios.instituicao.service.LogotipoService;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;

/** O logótipo da instituição: a coordenação troca-o; qualquer pessoa o vê (aparece na página de entrada). */
@RestController
public class LogotipoController {

    private final LogotipoService servico;

    public LogotipoController(LogotipoService servico) {
        this.servico = servico;
    }

    /** Sem login: diz se há logótipo e a sua versão (o endereço da imagem leva-a, para a troca se ver logo). */
    @GetMapping("/api/publico/identidade")
    public IdentidadeInstituicao identidade() {
        return servico.identidade();
    }

    /** Sem login: a imagem do logótipo; 404 se não houver. */
    @GetMapping("/api/publico/logotipo")
    public ResponseEntity<byte[]> logotipoPublico() {
        return servico.imagemPublica()
                .map(i -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(i.tipo()))
                        // O endereço muda a cada troca (?v=versão), por isso pode ficar guardado no navegador.
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic())
                        .body(i.bytes()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PutMapping(value = "/api/instituicao/logotipo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('INSTITUICAO')")
    public IdentidadeInstituicao guardar(@RequestParam("ficheiro") MultipartFile ficheiro, Authentication autor) {
        return servico.guardar(ficheiro, autor);
    }

    @DeleteMapping("/api/instituicao/logotipo")
    @PreAuthorize("hasRole('INSTITUICAO')")
    public IdentidadeInstituicao remover(Authentication autor) {
        return servico.remover(autor);
    }
}
