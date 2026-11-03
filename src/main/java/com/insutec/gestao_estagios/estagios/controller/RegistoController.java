package com.insutec.gestao_estagios.estagios.controller;

import com.insutec.gestao_estagios.estagios.dto.DevolucaoRequest;
import com.insutec.gestao_estagios.estagios.dto.FaltaRequest;
import com.insutec.gestao_estagios.estagios.dto.LoteRegistosRequest;
import com.insutec.gestao_estagios.estagios.dto.LoteRequest;
import com.insutec.gestao_estagios.estagios.dto.PorValidarResponse;
import com.insutec.gestao_estagios.estagios.dto.RegistoRequest;
import com.insutec.gestao_estagios.estagios.dto.RegistoResponse;
import com.insutec.gestao_estagios.estagios.entity.EstadoRegisto;
import com.insutec.gestao_estagios.estagios.service.RegistoService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** Registo diário (spec da Fase 4, §3). */
@RestController
@RequestMapping("/api")
public class RegistoController {

    private final RegistoService registos;

    public RegistoController(RegistoService registos) {
        this.registos = registos;
    }

    @PostMapping("/estagios/{id}/registos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ESTUDANTE')")
    public RegistoResponse criar(@PathVariable Long id, @Valid @RequestBody RegistoRequest pedido, Authentication autor) {
        return registos.criar(id, pedido, autor);
    }

    @GetMapping("/estagios/{id}/registos")
    @PreAuthorize(EstagioController.TODOS)
    public Page<RegistoResponse> listar(@PathVariable Long id,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                                        @RequestParam(required = false) EstadoRegisto estado,
                                        Pageable pageable, Authentication autor) {
        return registos.listar(id, de, ate, estado, pageable, autor);
    }

    @PutMapping("/registos/{id}")
    @PreAuthorize("hasRole('ESTUDANTE')")
    public RegistoResponse editar(@PathVariable Long id, @Valid @RequestBody RegistoRequest pedido, Authentication autor) {
        return registos.editar(id, pedido, autor);
    }

    @PostMapping("/registos/{id}/validar")
    @PreAuthorize("hasAnyRole('SUPERVISOR','ORIENTADOR')")
    public RegistoResponse validar(@PathVariable Long id, Authentication autor) {
        return registos.validar(id, autor);
    }

    @PostMapping("/registos/{id}/devolver")
    @PreAuthorize("hasAnyRole('SUPERVISOR','ORIENTADOR')")
    public RegistoResponse devolver(@PathVariable Long id, @Valid @RequestBody DevolucaoRequest pedido,
                                    Authentication autor) {
        return registos.devolver(id, pedido, autor);
    }

    @PostMapping("/registos/{id}/falta")
    @PreAuthorize("hasAnyRole('SUPERVISOR','ORIENTADOR')")
    public RegistoResponse marcarFalta(@PathVariable Long id, @Valid @RequestBody FaltaRequest pedido,
                                       Authentication autor) {
        return registos.marcarFalta(id, pedido, autor);
    }

    @PostMapping("/estagios/{id}/registos/validar-lote")
    @PreAuthorize("hasAnyRole('SUPERVISOR','ORIENTADOR')")
    public List<RegistoResponse> validarLote(@PathVariable Long id, @Valid @RequestBody LoteRequest pedido,
                                             Authentication autor) {
        return registos.validarLote(id, pedido, autor);
    }

    /** Os registos submetidos de todos os estagiários (supervisor) ou dos externos (orientador). */
    @GetMapping("/registos/por-validar")
    @PreAuthorize("hasAnyRole('SUPERVISOR','ORIENTADOR')")
    public List<PorValidarResponse> porValidar(Authentication autor) {
        return registos.porValidar(autor);
    }

    /** Validar de uma vez registos de vários estágios (tudo ou nada). */
    @PostMapping("/registos/validar-lote")
    @PreAuthorize("hasAnyRole('SUPERVISOR','ORIENTADOR')")
    public List<RegistoResponse> validarEntreEstagios(@Valid @RequestBody LoteRegistosRequest pedido, Authentication autor) {
        return registos.validarEntreEstagios(pedido, autor);
    }
}
