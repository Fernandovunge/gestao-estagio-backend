package com.insutec.gestao_estagios.estagios.controller;

import com.insutec.gestao_estagios.estagios.dto.EstagioResponse;
import com.insutec.gestao_estagios.estagios.dto.HistoricoEstagioResponse;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.service.ConsultaEstagioService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Estágio (spec da Fase 4, §10). */
@RestController
@RequestMapping("/api/estagios")
public class EstagioController {

    static final String TODOS = "hasAnyRole('ESTUDANTE','EMPRESA','SUPERVISOR','ORIENTADOR','INSTITUICAO','ADMIN')";

    private final ConsultaEstagioService consulta;

    public EstagioController(ConsultaEstagioService consulta) {
        this.consulta = consulta;
    }

    @GetMapping
    @PreAuthorize(TODOS)
    public Page<EstagioResponse> listar(@RequestParam(required = false) EstadoEstagio estado,
                                        @RequestParam(defaultValue = "false") boolean atrasado,
                                        @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable,
                                        Authentication autor) {
        return consulta.listar(autor, estado, atrasado, pageable);
    }

    @GetMapping("/meu")
    @PreAuthorize("hasRole('ESTUDANTE')")
    public EstagioResponse meu(Authentication autor) {
        return consulta.meu(autor);
    }

    @GetMapping("/{id}")
    @PreAuthorize(TODOS)
    public EstagioResponse detalhe(@PathVariable Long id, Authentication autor) {
        return consulta.detalhe(id, autor);
    }

    @GetMapping("/{id}/historico")
    @PreAuthorize(TODOS)
    public List<HistoricoEstagioResponse> historico(@PathVariable Long id, Authentication autor) {
        return consulta.historico(id, autor);
    }
}
