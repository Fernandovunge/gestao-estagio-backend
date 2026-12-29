package com.insutec.gestao_estagios.instituicao.controller;

import com.insutec.gestao_estagios.instituicao.dto.ContactosInstituicao;
import com.insutec.gestao_estagios.instituicao.dto.IdentidadeInstituicao;
import com.insutec.gestao_estagios.instituicao.dto.NomeInstituicao;
import com.insutec.gestao_estagios.instituicao.service.IdentidadeService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Os dados da instituição: todos os veem; o admin muda o nome e a sigla; a coordenação os contactos. */
@RestController
public class IdentidadeController {

    private final IdentidadeService servico;

    public IdentidadeController(IdentidadeService servico) {
        this.servico = servico;
    }

    /** Sem login: o nome, a sigla, os contactos e a versão do logótipo (o endereço da imagem leva-a). */
    @GetMapping("/api/publico/identidade")
    public IdentidadeInstituicao identidade() {
        return servico.publica();
    }

    @PutMapping("/api/admin/instituicao")
    @PreAuthorize("hasRole('ADMIN')")
    public IdentidadeInstituicao mudarNome(@Valid @RequestBody NomeInstituicao pedido) {
        return servico.mudarNome(pedido);
    }

    @PutMapping("/api/instituicao/contactos")
    @PreAuthorize("hasRole('INSTITUICAO')")
    public IdentidadeInstituicao guardarContactos(@Valid @RequestBody ContactosInstituicao pedido, Authentication autor) {
        return servico.guardarContactos(pedido, autor);
    }
}
