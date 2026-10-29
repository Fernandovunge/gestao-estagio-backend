package com.insutec.gestao_estagios.estagios.controller;

import com.insutec.gestao_estagios.estagios.dto.DataFimRequest;
import com.insutec.gestao_estagios.estagios.dto.EstagioResponse;
import com.insutec.gestao_estagios.estagios.dto.OrientadorRequest;
import com.insutec.gestao_estagios.estagios.dto.PreparacaoRequest;
import com.insutec.gestao_estagios.estagios.dto.SupervisorRequest;
import com.insutec.gestao_estagios.estagios.service.EstagioService;
import jakarta.validation.Valid;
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
    private final EstagioService estagioService;

    public EstagioController(ConsultaEstagioService consulta, EstagioService estagioService) {
        this.consulta = consulta;
        this.estagioService = estagioService;
    }

    @PutMapping("/{id}/preparacao")
    @PreAuthorize("hasRole('EMPRESA')")
    public EstagioResponse preparar(@PathVariable Long id, @Valid @RequestBody PreparacaoRequest pedido,
                                    Authentication autor) {
        return estagioService.preparar(id, pedido, autor);
    }

    @PatchMapping("/{id}/supervisor")
    @PreAuthorize("hasRole('EMPRESA')")
    public EstagioResponse trocarSupervisor(@PathVariable Long id, @Valid @RequestBody SupervisorRequest pedido,
                                            Authentication autor) {
        return estagioService.trocarSupervisor(id, pedido, autor);
    }

    @PatchMapping("/{id}/data-fim")
    @PreAuthorize("hasRole('EMPRESA')")
    public EstagioResponse mudarDataFim(@PathVariable Long id, @Valid @RequestBody DataFimRequest pedido,
                                        Authentication autor) {
        return estagioService.mudarDataFim(id, pedido, autor);
    }

    @PatchMapping("/{id}/orientador")
    @PreAuthorize("hasRole('INSTITUICAO')")
    public EstagioResponse atribuirOrientador(@PathVariable Long id, @Valid @RequestBody OrientadorRequest pedido,
                                              Authentication autor) {
        return estagioService.atribuirOrientador(id, pedido, autor);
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
