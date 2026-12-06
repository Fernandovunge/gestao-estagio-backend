package com.insutec.gestao_estagios.avaliacao.controller;

import com.insutec.gestao_estagios.avaliacao.dto.AvaliacaoResponse;
import com.insutec.gestao_estagios.avaliacao.dto.AvaliacaoResumoResponse;
import com.insutec.gestao_estagios.avaliacao.dto.ClassificacaoRequest;
import com.insutec.gestao_estagios.avaliacao.dto.FechoRequest;
import com.insutec.gestao_estagios.avaliacao.dto.MotivoReaberturaRequest;
import com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao;
import com.insutec.gestao_estagios.avaliacao.service.ClassificacaoService;
import com.insutec.gestao_estagios.avaliacao.service.ConsultaAvaliacaoService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** Avaliação do estágio (spec Fase 5, §7–§8). */
@RestController
@RequestMapping("/api")
public class AvaliacaoController {

    private final ConsultaAvaliacaoService consulta;
    private final ClassificacaoService classificacao;

    public AvaliacaoController(ConsultaAvaliacaoService consulta, ClassificacaoService classificacao) {
        this.consulta = consulta;
        this.classificacao = classificacao;
    }

    @GetMapping("/estagios/{id}/avaliacao")
    @PreAuthorize("hasAnyRole('ESTUDANTE','EMPRESA','SUPERVISOR','ORIENTADOR','INSTITUICAO','ADMIN','COORDENADOR_CURSO')")
    public AvaliacaoResponse detalhe(@PathVariable Long id, Authentication autor) {
        return consulta.detalhe(id, autor);
    }

    @PutMapping("/estagios/{id}/avaliacao/classificacao")
    @PreAuthorize("hasRole('ORIENTADOR')")
    public AvaliacaoResponse classificar(@PathVariable Long id, @Valid @RequestBody ClassificacaoRequest pedido,
                                         Authentication autor) {
        return classificacao.guardar(id, pedido, autor);
    }

    @PostMapping("/estagios/{id}/avaliacao/fechar")
    @PreAuthorize("hasRole('ORIENTADOR')")
    public AvaliacaoResponse fechar(@PathVariable Long id, @RequestBody(required = false) FechoRequest pedido,
                                    Authentication autor) {
        return classificacao.fechar(id, pedido, autor);
    }

    @PostMapping("/estagios/{id}/avaliacao/reabrir")
    @PreAuthorize("hasRole('INSTITUICAO')")
    public AvaliacaoResponse reabrir(@PathVariable Long id, @Valid @RequestBody MotivoReaberturaRequest pedido,
                                     Authentication autor) {
        return classificacao.reabrir(id, pedido, autor);
    }

    @GetMapping("/avaliacoes")
    @PreAuthorize("hasAnyRole('ORIENTADOR','INSTITUICAO','ADMIN')")
    public Page<AvaliacaoResumoResponse> listar(@RequestParam(required = false) EstadoAvaliacao estado,
                                                @RequestParam(defaultValue = "false") boolean pendentes,
                                                Pageable pageable, Authentication autor) {
        return consulta.listar(autor, estado, pendentes, pageable);
    }
}
