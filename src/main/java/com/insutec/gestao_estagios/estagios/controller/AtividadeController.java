package com.insutec.gestao_estagios.estagios.controller;

import com.insutec.gestao_estagios.estagios.dto.AplicarModeloRequest;
import com.insutec.gestao_estagios.estagios.dto.AtividadeDetalheResponse;
import com.insutec.gestao_estagios.estagios.dto.AtividadePorValidarResponse;
import com.insutec.gestao_estagios.estagios.dto.DecisaoAtividadeRequest;
import com.insutec.gestao_estagios.estagios.dto.NovoPrazoRequest;
import com.insutec.gestao_estagios.estagios.dto.AtividadeResponse;
import com.insutec.gestao_estagios.estagios.dto.PlanoEstagioRequest;
import com.insutec.gestao_estagios.estagios.dto.PlanoEstagioResponse;
import com.insutec.gestao_estagios.estagios.dto.PlanoRequest;
import com.insutec.gestao_estagios.estagios.dto.PedirCorrecoesRequest;
import com.insutec.gestao_estagios.estagios.dto.MarcarTarefaRequest;
import com.insutec.gestao_estagios.estagios.dto.OrdenarTarefasRequest;
import com.insutec.gestao_estagios.estagios.dto.TarefaFeitaResponse;
import com.insutec.gestao_estagios.estagios.dto.TarefaRequest;
import com.insutec.gestao_estagios.estagios.service.TarefaAtividadeService;
import com.insutec.gestao_estagios.estagios.service.DecisaoAtividadeService;
import com.insutec.gestao_estagios.estagios.service.PlanoEstagioService;
import com.insutec.gestao_estagios.estagios.service.SubmissaoAtividadeService;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

/** Plano de atividades do estágio, entregas e decisões (spec 2026-11-15). */
@RestController
@RequestMapping("/api")
public class AtividadeController {

    private final PlanoEstagioService plano;
    private final SubmissaoAtividadeService submissoes;
    private final DecisaoAtividadeService decisoes;
    private final TarefaAtividadeService tarefas;

    public AtividadeController(PlanoEstagioService plano, SubmissaoAtividadeService submissoes,
                               DecisaoAtividadeService decisoes, TarefaAtividadeService tarefas) {
        this.tarefas = tarefas;
        this.plano = plano;
        this.submissoes = submissoes;
        this.decisoes = decisoes;
    }

    // ---------- Tarefas (passos) de uma atividade — spec 2026-11-16 §5 ----------

    /** Tarefas feitas em cada dia, para o diário (spec 2026-12-11). */
    @GetMapping("/estagios/{id}/tarefas-feitas")
    public List<TarefaFeitaResponse> tarefasFeitas(@PathVariable Long id,
                                                   @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                                                   @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                                                   Authentication autor) {
        return tarefas.feitasEntre(id, de, ate, autor);
    }

    @PostMapping("/atividades/{id}/tarefas")
    @PreAuthorize("hasAnyRole('EMPRESA', 'SUPERVISOR', 'ORIENTADOR')")
    public AtividadeDetalheResponse criarTarefa(@PathVariable Long id, @Valid @RequestBody TarefaRequest pedido,
                                                Authentication autor) {
        return tarefas.criar(id, pedido, autor);
    }

    @PutMapping("/atividades/{id}/tarefas/ordem")
    @PreAuthorize("hasAnyRole('EMPRESA', 'SUPERVISOR', 'ORIENTADOR')")
    public AtividadeDetalheResponse ordenarTarefas(@PathVariable Long id, @Valid @RequestBody OrdenarTarefasRequest pedido,
                                                   Authentication autor) {
        return tarefas.ordenar(id, pedido.ids(), pedido.justificacao(), autor);
    }

    @PutMapping("/atividades/{id}/tarefas/{tarefaId}")
    @PreAuthorize("hasAnyRole('EMPRESA', 'SUPERVISOR', 'ORIENTADOR')")
    public AtividadeDetalheResponse editarTarefa(@PathVariable Long id, @PathVariable Long tarefaId,
                                                 @Valid @RequestBody TarefaRequest pedido, Authentication autor) {
        return tarefas.editar(id, tarefaId, pedido, autor);
    }

    @DeleteMapping("/atividades/{id}/tarefas/{tarefaId}")
    @PreAuthorize("hasAnyRole('EMPRESA', 'SUPERVISOR', 'ORIENTADOR')")
    public AtividadeDetalheResponse apagarTarefa(@PathVariable Long id, @PathVariable Long tarefaId,
                                                 @RequestParam(required = false) String justificacao, Authentication autor) {
        return tarefas.apagar(id, tarefaId, justificacao, autor);
    }

    @PostMapping("/atividades/{id}/tarefas/{tarefaId}/marcar")
    @PreAuthorize("hasRole('ESTUDANTE')")
    public AtividadeDetalheResponse marcarTarefa(@PathVariable Long id, @PathVariable Long tarefaId,
                                                 @Valid @RequestBody MarcarTarefaRequest pedido, Authentication autor) {
        return tarefas.marcar(id, tarefaId, pedido.feita(), autor);
    }

    @PostMapping("/atividades/{id}/comecar")
    @PreAuthorize("hasRole('ESTUDANTE')")
    public AtividadeDetalheResponse comecar(@PathVariable Long id, Authentication autor) {
        return tarefas.comecar(id, autor);
    }

    @GetMapping("/estagios/{id}/atividades")
    public List<AtividadeResponse> listar(@PathVariable Long id, Authentication autor) {
        return plano.listar(id, autor);
    }

    /** Cabeçalho do plano: enquadramento, objetivos, competências, fases e histórico (spec 2026-11-16). */
    @GetMapping("/estagios/{id}/plano")
    public PlanoEstagioResponse obterPlano(@PathVariable Long id, Authentication autor) {
        return plano.obterPlano(id, autor);
    }

    @PutMapping("/estagios/{id}/plano")
    @PreAuthorize("hasAnyRole('EMPRESA', 'ORIENTADOR')")
    public PlanoEstagioResponse gravarPlano(@PathVariable Long id, @Valid @RequestBody PlanoEstagioRequest pedido,
                                            Authentication autor) {
        return plano.gravarPlano(id, pedido, autor);
    }

    @PutMapping("/estagios/{id}/atividades")
    @PreAuthorize("hasAnyRole('EMPRESA', 'ORIENTADOR', 'SUPERVISOR')")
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

    @GetMapping("/atividades/por-validar")
    @PreAuthorize("hasAnyRole('SUPERVISOR', 'ORIENTADOR')")
    public List<AtividadePorValidarResponse> porValidar(Authentication autor) {
        return decisoes.porValidar(autor);
    }

    @PostMapping("/atividades/{id}/validar")
    @PreAuthorize("hasAnyRole('SUPERVISOR', 'ORIENTADOR')")
    public AtividadeDetalheResponse validar(@PathVariable Long id,
                                            @Valid @RequestBody(required = false) DecisaoAtividadeRequest pedido,
                                            Authentication autor) {
        return decisoes.validar(id, pedido, autor);
    }

    @PostMapping("/atividades/{id}/rejeitar")
    @PreAuthorize("hasAnyRole('SUPERVISOR', 'ORIENTADOR')")
    public AtividadeDetalheResponse rejeitar(@PathVariable Long id,
                                             @Valid @RequestBody(required = false) DecisaoAtividadeRequest pedido,
                                             Authentication autor) {
        return decisoes.rejeitar(id, pedido, autor);
    }

    /** "Pedir correções": o estagiário envia uma nova versão (spec 2026-11-16 §6). */
    @PostMapping("/atividades/{id}/pedir-correcoes")
    @PreAuthorize("hasAnyRole('SUPERVISOR', 'ORIENTADOR')")
    public AtividadeDetalheResponse pedirCorrecoes(@PathVariable Long id, @Valid @RequestBody PedirCorrecoesRequest pedido,
                                                   Authentication autor) {
        return decisoes.pedirCorrecoes(id, pedido, autor);
    }

    @PostMapping("/atividades/{id}/novo-prazo")
    @PreAuthorize("hasAnyRole('SUPERVISOR', 'ORIENTADOR')")
    public AtividadeDetalheResponse novoPrazo(@PathVariable Long id, @Valid @RequestBody NovoPrazoRequest pedido,
                                              Authentication autor) {
        return decisoes.novoPrazo(id, pedido, autor);
    }
}
