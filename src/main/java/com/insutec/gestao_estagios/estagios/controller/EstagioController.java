package com.insutec.gestao_estagios.estagios.controller;

import com.insutec.gestao_estagios.estagios.dto.AcompanhamentoRequest;
import com.insutec.gestao_estagios.estagios.dto.AcompanhamentoResponse;
import com.insutec.gestao_estagios.estagios.service.AcompanhamentoService;
import com.insutec.gestao_estagios.estagios.dto.HorarioEstagio;
import com.insutec.gestao_estagios.estagios.dto.DataFimRequest;
import com.insutec.gestao_estagios.estagios.dto.EstagioResponse;
import com.insutec.gestao_estagios.estagios.dto.FiltroEstagios;
import com.insutec.gestao_estagios.estagios.dto.OrientadorLoteRequest;
import com.insutec.gestao_estagios.estagios.service.LoteService;
import com.insutec.gestao_estagios.estagios.dto.HorarioRequest;
import com.insutec.gestao_estagios.estagios.dto.OrientadorRequest;
import com.insutec.gestao_estagios.estagios.dto.PreparacaoRequest;
import com.insutec.gestao_estagios.estagios.dto.SupervisorRequest;
import com.insutec.gestao_estagios.estagios.service.EstagioService;
import com.insutec.gestao_estagios.estagios.service.ResumoService;
import com.insutec.gestao_estagios.estagios.dto.ResumoResponse;
import com.insutec.gestao_estagios.estagios.service.InterrupcaoService;
import com.insutec.gestao_estagios.estagios.dto.MotivoRequest;
import com.insutec.gestao_estagios.estagios.dto.PedidoInterrupcaoResponse;
import org.springframework.http.HttpStatus;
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
    private final InterrupcaoService interrupcao;
    private final ResumoService resumoService;
    private final AcompanhamentoService acompanhamento;
    private final LoteService lote;

    public EstagioController(ConsultaEstagioService consulta, EstagioService estagioService,
                             InterrupcaoService interrupcao, ResumoService resumoService,
                             AcompanhamentoService acompanhamento, LoteService lote) {
        this.consulta = consulta;
        this.estagioService = estagioService;
        this.interrupcao = interrupcao;
        this.resumoService = resumoService;
        this.acompanhamento = acompanhamento;
        this.lote = lote;
    }

    @GetMapping("/{id}/resumo")
    @PreAuthorize(TODOS)
    public ResumoResponse resumo(@PathVariable Long id, Authentication autor) {
        return resumoService.resumo(id, autor);
    }

    @PostMapping("/{id}/interromper")
    @PreAuthorize("hasRole('INSTITUICAO')")
    public EstagioResponse interromper(@PathVariable Long id, @Valid @RequestBody MotivoRequest pedido,
                                       Authentication autor) {
        return interrupcao.interromper(id, pedido, autor);
    }

    @PostMapping("/{id}/pedidos-interrupcao")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ESTUDANTE','EMPRESA')")
    public PedidoInterrupcaoResponse pedirInterrupcao(@PathVariable Long id, @Valid @RequestBody MotivoRequest pedido,
                                                      Authentication autor) {
        return interrupcao.pedir(id, pedido, autor);
    }

    @GetMapping("/{id}/pedidos-interrupcao")
    @PreAuthorize(TODOS)
    public List<PedidoInterrupcaoResponse> pedidosInterrupcao(@PathVariable Long id, Authentication autor) {
        return interrupcao.pedidos(id, autor);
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

    @PatchMapping("/{id}/horario")
    @PreAuthorize("hasAnyRole('EMPRESA','SUPERVISOR','ORIENTADOR')")
    public EstagioResponse alterarHorario(@PathVariable Long id, @Valid @RequestBody HorarioRequest pedido,
                                          Authentication autor) {
        return estagioService.alterarHorario(id, pedido, autor);
    }

    /** Estágio externo: o orientador confirma (e pode corrigir) o horário da empresa. Corpo opcional. */
    @PatchMapping("/{id}/confirmar-horario")
    @PreAuthorize("hasRole('ORIENTADOR')")
    public EstagioResponse confirmarHorario(@PathVariable Long id,
                                            @Valid @RequestBody(required = false) HorarioEstagio correcoes,
                                            Authentication autor) {
        return estagioService.confirmarHorario(id, correcoes, autor);
    }

    @PatchMapping("/{id}/acompanhamento")
    @PreAuthorize("hasRole('ORIENTADOR')")
    public EstagioResponse definirAcompanhamento(@PathVariable Long id,
                                                 @Valid @RequestBody AcompanhamentoRequest pedido,
                                                 Authentication autor) {
        return estagioService.definirAcompanhamento(id, pedido, autor);
    }

    @PatchMapping("/{id}/data-fim")
    @PreAuthorize("hasAnyRole('EMPRESA','ORIENTADOR')")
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

    /** Coordenação: o mesmo orientador para vários estágios (tudo ou nada). */
    @PatchMapping("/orientador-lote")
    @PreAuthorize("hasRole('INSTITUICAO')")
    public List<EstagioResponse> atribuirOrientadorAVarios(@Valid @RequestBody OrientadorLoteRequest pedido, Authentication autor) {
        return lote.orientador(pedido, autor);
    }

    @GetMapping
    @PreAuthorize(TODOS)
    public Page<EstagioResponse> listar(@RequestParam(required = false) EstadoEstagio estado,
                                        @RequestParam(defaultValue = "false") boolean atrasado,
                                        @RequestParam(defaultValue = "false") boolean semOrientador,
                                        @RequestParam(defaultValue = "false") boolean interrupcaoPedida,
                                        @RequestParam(required = false) String termo,
                                        @RequestParam(required = false) Long cursoId,
                                        @RequestParam(required = false) Long orientadorId,
                                        @RequestParam(required = false) FiltroEstagios.TipoEstagio tipo,
                                        @RequestParam(defaultValue = "false") boolean semInterrompidos,
                                        @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate de,
                                        @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate ate,
                                        @RequestParam(required = false) Long empresaId,
                                        @RequestParam(defaultValue = "false") boolean aDecorrer,
                                        @RequestParam(required = false) String avaliacao,
                                        @RequestParam(defaultValue = "false") boolean ultimo,
                                        @RequestParam(required = false) Long anoLetivoId,
                                        @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable,
                                        Authentication autor) {
        return consulta.listar(autor, new FiltroEstagios(estado, atrasado, semOrientador, interrupcaoPedida, termo, cursoId,
                orientadorId, tipo, semInterrompidos, de, ate, empresaId, aDecorrer, avaliacao, ultimo, anoLetivoId), pageable);
    }

    /** Os números dos cartões da lista (os mesmos filtros, sem o estado nem a avaliação). */
    @GetMapping("/contagens")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public EstagioResponse.Contagens contagens(@RequestParam(defaultValue = "false") boolean atrasado,
                                        @RequestParam(defaultValue = "false") boolean semOrientador,
                                        @RequestParam(defaultValue = "false") boolean interrupcaoPedida,
                                        @RequestParam(required = false) String termo,
                                        @RequestParam(required = false) Long cursoId,
                                        @RequestParam(required = false) Long orientadorId,
                                        @RequestParam(required = false) FiltroEstagios.TipoEstagio tipo,
                                        @RequestParam(defaultValue = "false") boolean semInterrompidos,
                                        @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate de,
                                        @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate ate,
                                        @RequestParam(required = false) Long empresaId,
                                        @RequestParam(defaultValue = "false") boolean aDecorrer,
                                        @RequestParam(defaultValue = "false") boolean ultimo,
                                        @RequestParam(required = false) Long anoLetivoId,
                                        Authentication autor) {
        return consulta.contagens(autor, new FiltroEstagios(null, atrasado, semOrientador, interrupcaoPedida, termo, cursoId,
                orientadorId, tipo, semInterrompidos, de, ate, empresaId, aDecorrer, null, ultimo, anoLetivoId));
    }

    /** Os estágios do orientador ou do supervisor com o progresso e o que está pendente (painel). */
    @GetMapping("/acompanhamento")
    @PreAuthorize("hasAnyRole('ORIENTADOR','SUPERVISOR','EMPRESA')")
    public List<AcompanhamentoResponse> acompanhamento(@RequestParam(defaultValue = "false") boolean todos,
                                                       Authentication autor) {
        return acompanhamento.listar(todos, autor);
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
