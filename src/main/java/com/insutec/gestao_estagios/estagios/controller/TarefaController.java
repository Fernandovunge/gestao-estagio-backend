package com.insutec.gestao_estagios.estagios.controller;

import com.insutec.gestao_estagios.estagios.dto.MotivoCurtoRequest;
import com.insutec.gestao_estagios.estagios.dto.TarefaDetalheResponse;
import com.insutec.gestao_estagios.estagios.dto.TarefaRequest;
import com.insutec.gestao_estagios.estagios.dto.TarefaResponse;
import com.insutec.gestao_estagios.estagios.entity.EstadoTarefa;
import com.insutec.gestao_estagios.estagios.service.TarefaService;
import jakarta.validation.Valid;
import com.insutec.gestao_estagios.estagios.dto.TarefaLoteRequest;
import com.insutec.gestao_estagios.estagios.service.LoteService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Tarefas (spec da Fase 4, §5). */
@RestController
@RequestMapping("/api")
public class TarefaController {

    private final TarefaService tarefas;
    private final LoteService lote;

    public TarefaController(TarefaService tarefas, LoteService lote) {
        this.tarefas = tarefas;
        this.lote = lote;
    }

    @GetMapping("/estagios/{id}/tarefas")
    @PreAuthorize(EstagioController.TODOS)
    public List<TarefaResponse> listar(@PathVariable Long id, @RequestParam(required = false) EstadoTarefa estado,
                                       Authentication autor) {
        return tarefas.listar(id, estado, autor);
    }

    @PostMapping("/estagios/{id}/tarefas")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('SUPERVISOR','ORIENTADOR')")
    public TarefaResponse criar(@PathVariable Long id, @Valid @RequestBody TarefaRequest pedido, Authentication autor) {
        return tarefas.criar(id, pedido, autor);
    }

    @GetMapping("/tarefas/{id}")
    @PreAuthorize(EstagioController.TODOS)
    public TarefaDetalheResponse detalhe(@PathVariable Long id, Authentication autor) {
        return tarefas.detalhe(id, autor);
    }

    @PutMapping("/tarefas/{id}")
    @PreAuthorize("hasAnyRole('SUPERVISOR','ORIENTADOR')")
    public TarefaResponse editar(@PathVariable Long id, @Valid @RequestBody TarefaRequest pedido, Authentication autor) {
        return tarefas.editar(id, pedido, autor);
    }

    @PostMapping("/tarefas/{id}/concluir")
    @PreAuthorize("hasAnyRole('ESTUDANTE','SUPERVISOR','ORIENTADOR')")
    public TarefaResponse concluir(@PathVariable Long id, Authentication autor) {
        return tarefas.concluir(id, autor);
    }

    @PostMapping("/tarefas/{id}/reabrir")
    @PreAuthorize("hasAnyRole('SUPERVISOR','ORIENTADOR')")
    public TarefaResponse reabrir(@PathVariable Long id, @Valid @RequestBody MotivoCurtoRequest pedido,
                                  Authentication autor) {
        return tarefas.reabrir(id, pedido, autor);
    }

    @PostMapping("/tarefas/{id}/cancelar")
    @PreAuthorize("hasAnyRole('SUPERVISOR','ORIENTADOR')")
    public TarefaResponse cancelar(@PathVariable Long id, @Valid @RequestBody MotivoCurtoRequest pedido,
                                   Authentication autor) {
        return tarefas.cancelar(id, pedido, autor);
    }

    /** A mesma tarefa para vários estágios (tudo ou nada). */
    @PostMapping("/tarefas/lote")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('SUPERVISOR','ORIENTADOR')")
    public List<TarefaResponse> criarParaVarios(@Valid @RequestBody TarefaLoteRequest pedido, Authentication autor) {
        return lote.tarefas(pedido, autor);
    }
}
