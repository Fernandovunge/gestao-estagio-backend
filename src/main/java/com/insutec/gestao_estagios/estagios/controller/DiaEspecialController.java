package com.insutec.gestao_estagios.estagios.controller;

import com.insutec.gestao_estagios.estagios.dto.DiaEspecialRequest;
import com.insutec.gestao_estagios.estagios.dto.DiaEspecialResponse;
import com.insutec.gestao_estagios.estagios.service.DiaEspecialService;
import jakarta.validation.Valid;
import com.insutec.gestao_estagios.estagios.dto.DiaEspecialLoteRequest;
import com.insutec.gestao_estagios.estagios.service.LoteService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Dias especiais (spec da Fase 4, §4). */
@RestController
@RequestMapping("/api")
public class DiaEspecialController {

    private final DiaEspecialService dias;
    private final LoteService lote;

    public DiaEspecialController(DiaEspecialService dias, LoteService lote) {
        this.dias = dias;
        this.lote = lote;
    }

    @GetMapping("/estagios/{id}/dias-especiais")
    @PreAuthorize(EstagioController.TODOS)
    public List<DiaEspecialResponse> listar(@PathVariable Long id, Authentication autor) {
        return dias.listar(id, autor);
    }

    @PostMapping("/estagios/{id}/dias-especiais")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('SUPERVISOR','ORIENTADOR')")
    public DiaEspecialResponse marcar(@PathVariable Long id, @Valid @RequestBody DiaEspecialRequest pedido,
                                      Authentication autor) {
        return dias.marcar(id, pedido, autor);
    }

    @DeleteMapping("/dias-especiais/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('SUPERVISOR','ORIENTADOR')")
    public void apagar(@PathVariable Long id, Authentication autor) {
        dias.apagar(id, autor);
    }

    /** O mesmo dia especial para vários estágios (tudo ou nada). */
    @PostMapping("/dias-especiais/lote")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('SUPERVISOR','ORIENTADOR')")
    public List<DiaEspecialResponse> marcarParaVarios(@Valid @RequestBody DiaEspecialLoteRequest pedido,
                                                      Authentication autor) {
        return lote.dias(pedido, autor);
    }
}
