package com.insutec.gestao_estagios.estagios.controller;

import com.insutec.gestao_estagios.estagios.dto.AplicarModeloRequest;
import com.insutec.gestao_estagios.estagios.dto.AtividadeDetalheResponse;
import com.insutec.gestao_estagios.estagios.dto.AtividadeResponse;
import com.insutec.gestao_estagios.estagios.dto.PlanoRequest;
import com.insutec.gestao_estagios.estagios.service.PlanoEstagioService;
import com.insutec.gestao_estagios.estagios.service.SubmissaoAtividadeService;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** Plano de atividades do estágio, entregas e decisões (spec 2026-11-15). */
@RestController
@RequestMapping("/api")
public class AtividadeController {

    private final PlanoEstagioService plano;
    private final SubmissaoAtividadeService submissoes;

    public AtividadeController(PlanoEstagioService plano, SubmissaoAtividadeService submissoes) {
        this.plano = plano;
        this.submissoes = submissoes;
    }

    @GetMapping("/estagios/{id}/atividades")
    public List<AtividadeResponse> listar(@PathVariable Long id, Authentication autor) {
        return plano.listar(id, autor);
    }

    @PutMapping("/estagios/{id}/atividades")
    @PreAuthorize("hasAnyRole('EMPRESA', 'ORIENTADOR')")
    public List<AtividadeResponse> gravar(@PathVariable Long id, @Valid @RequestBody PlanoRequest pedido,
                                          Authentication autor) {
        return plano.gravar(id, pedido, autor);
    }

    @PostMapping("/estagios/{id}/atividades/aplicar-modelo")
    @PreAuthorize("hasRole('EMPRESA')")
    public List<AtividadeResponse> aplicarModelo(@PathVariable Long id, @Valid @RequestBody AplicarModeloRequest pedido,
                                                 Authentication autor) {
        return plano.aplicarModelo(id, pedido.modeloId(), autor);
    }

    @GetMapping("/atividades/{id}")
    public AtividadeDetalheResponse obter(@PathVariable Long id, Authentication autor) {
        return submissoes.obter(id, autor);
    }

    /** Uma entrega nunca é alterada: não há PUT para atividades. */
    @PostMapping(value = "/atividades/{id}/submeter", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ESTUDANTE')")
    public AtividadeDetalheResponse submeter(@PathVariable Long id, @RequestParam("descricao") String descricao,
                                             @RequestParam(value = "anexos", required = false) List<MultipartFile> anexos,
                                             Authentication autor) {
        return submissoes.submeter(id, descricao, anexos, autor);
    }

    @GetMapping("/atividades/anexos/{ficheiroId}")
    public ResponseEntity<Resource> anexo(@PathVariable Long ficheiroId, Authentication autor) {
        return submissoes.anexo(ficheiroId, autor);
    }
}
