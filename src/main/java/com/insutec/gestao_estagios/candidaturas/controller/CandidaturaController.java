package com.insutec.gestao_estagios.candidaturas.controller;

import com.insutec.gestao_estagios.candidaturas.dto.AprovarRequest;
import com.insutec.gestao_estagios.candidaturas.dto.CandidatarRequest;
import com.insutec.gestao_estagios.candidaturas.dto.CandidaturaResponse;
import com.insutec.gestao_estagios.candidaturas.dto.DecisaoRequest;
import com.insutec.gestao_estagios.candidaturas.dto.EntrevistaRequest;
import com.insutec.gestao_estagios.candidaturas.dto.DocumentoVisivelResponse;
import com.insutec.gestao_estagios.candidaturas.dto.HistoricoResponse;
import com.insutec.gestao_estagios.candidaturas.service.DocumentosCandidatoService;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.service.CandidaturaService;
import com.insutec.gestao_estagios.candidaturas.service.ConsultaCandidaturaService;
import com.insutec.gestao_estagios.estudantes.dto.PerfilEstudanteResponse;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;

import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import com.insutec.gestao_estagios.candidaturas.service.SelecaoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class CandidaturaController {

    private final CandidaturaService candidaturaService;
    private final SelecaoService selecaoService;
    private final ConsultaCandidaturaService consulta;
    private final DocumentosCandidatoService documentosCandidato;

    public CandidaturaController(CandidaturaService candidaturaService, SelecaoService selecaoService,
                                 ConsultaCandidaturaService consulta,
                                 DocumentosCandidatoService documentosCandidato) {
        this.candidaturaService = candidaturaService;
        this.selecaoService = selecaoService;
        this.consulta = consulta;
        this.documentosCandidato = documentosCandidato;
    }

    @GetMapping("/candidaturas/{id}/candidato/documentos")
    @PreAuthorize("hasRole('EMPRESA')")
    public List<DocumentoVisivelResponse> documentosDoCandidato(@PathVariable Long id, Authentication autenticacao) {
        return documentosCandidato.listar(id, autenticacao);
    }

    @GetMapping("/candidaturas/{id}/candidato/documentos/{documentoId}/ficheiro")
    @PreAuthorize("hasRole('EMPRESA')")
    public ResponseEntity<Resource> ficheiroDoCandidato(@PathVariable Long id, @PathVariable Long documentoId,
                                                        Authentication autenticacao) {
        return documentosCandidato.descarregar(id, documentoId, autenticacao);
    }

    // ---------- consultas ----------

    @GetMapping("/candidaturas/minhas")
    @PreAuthorize("hasRole('ESTUDANTE')")
    public Page<CandidaturaResponse> minhas(@RequestParam(required = false) EstadoCandidatura estado,
                                            @PageableDefault(size = 20) Pageable pageable,
                                            Authentication autenticacao) {
        return consulta.minhas(estado, pageable, autenticacao);
    }

    @GetMapping("/candidaturas/empresa")
    @PreAuthorize("hasRole('EMPRESA')")
    public Page<CandidaturaResponse> daEmpresa(@RequestParam(required = false) Long vagaId,
                                               @RequestParam(required = false) EstadoCandidatura estado,
                                               @RequestParam(required = false) String ordenar,
                                               @PageableDefault(size = 20) Pageable pageable,
                                               Authentication autenticacao) {
        return consulta.daEmpresa(vagaId, estado, ordenar, pageable, autenticacao);
    }

    @GetMapping("/candidaturas")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO', 'ORIENTADOR')")
    public Page<CandidaturaResponse> daInstituicao(@RequestParam(required = false) List<EstadoCandidatura> estado,
                                                   @RequestParam(required = false) Long vagaId,
                                                   @RequestParam(required = false) Long estudanteId,
                                                   @RequestParam(required = false) Long cursoId,
                                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                                                   @RequestParam(required = false) String termo,
                                                   @RequestParam(required = false) Long empresaId,
                                                   @RequestParam(required = false) Long anoLetivoId,
                                                   @PageableDefault(size = 20) Pageable pageable,
                                                   Authentication autenticacao) {
        return consulta.daInstituicao(new ConsultaCandidaturaService.FiltroCandidaturas(estado, vagaId, estudanteId,
                cursoId, de, ate, termo, empresaId, anoLetivoId), pageable, autenticacao);
    }

    /** Os números dos cartões da lista da coordenação (os mesmos filtros, sem o estado). */
    @GetMapping("/candidaturas/contagens")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public ConsultaCandidaturaService.Contagens contagens(@RequestParam(required = false) Long cursoId,
                                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                                                         @RequestParam(required = false) String termo,
                                                         @RequestParam(required = false) Long empresaId,
                                                         @RequestParam(required = false) Long anoLetivoId,
                                                         Authentication autenticacao) {
        return consulta.contagens(new ConsultaCandidaturaService.FiltroCandidaturas(null, null, null, cursoId, de, ate,
                termo, empresaId, anoLetivoId), autenticacao);
    }

    @GetMapping("/candidaturas/{id}")
    @PreAuthorize("hasAnyRole('ESTUDANTE', 'EMPRESA', 'ADMIN', 'INSTITUICAO', 'ORIENTADOR')")
    public CandidaturaResponse detalhe(@PathVariable Long id, Authentication autenticacao) {
        return consulta.detalhe(id, autenticacao);
    }

    @GetMapping("/candidaturas/{id}/historico")
    @PreAuthorize("hasAnyRole('ESTUDANTE', 'EMPRESA', 'ADMIN', 'INSTITUICAO', 'ORIENTADOR')")
    public List<HistoricoResponse> historico(@PathVariable Long id, Authentication autenticacao) {
        return consulta.historico(id, autenticacao);
    }

    @GetMapping("/candidaturas/{id}/candidato")
    @PreAuthorize("hasRole('EMPRESA')")
    public PerfilEstudanteResponse candidato(@PathVariable Long id, Authentication autenticacao) {
        return consulta.candidato(id, autenticacao);
    }

    @GetMapping("/candidaturas/{id}/candidato/cv")
    @PreAuthorize("hasRole('EMPRESA')")
    public ResponseEntity<Resource> cvDoCandidato(@PathVariable Long id, Authentication autenticacao) {
        return consulta.cvDoCandidato(id, autenticacao);
    }

    // ---------- estudante ----------

    @PostMapping("/candidaturas/{id}/confirmar")
    @PreAuthorize("hasRole('ESTUDANTE')")
    public CandidaturaResponse confirmar(@PathVariable Long id, Authentication autenticacao) {
        return candidaturaService.confirmar(id, autenticacao);
    }

    @PostMapping("/candidaturas/{id}/recusar")
    @PreAuthorize("hasRole('ESTUDANTE')")
    public CandidaturaResponse recusar(@PathVariable Long id, Authentication autenticacao) {
        return candidaturaService.recusar(id, autenticacao);
    }

    @PostMapping("/candidaturas/{id}/desistir")
    @PreAuthorize("hasRole('ESTUDANTE')")
    public CandidaturaResponse desistir(@PathVariable Long id, Authentication autenticacao) {
        return candidaturaService.desistir(id, autenticacao);
    }

    // ---------- empresa ----------

    /** Marca ou reagenda a entrevista. */
    @PutMapping("/candidaturas/{id}/entrevista")
    @PreAuthorize("hasRole('EMPRESA')")
    public CandidaturaResponse marcarEntrevista(@PathVariable Long id,
                                                @Valid @RequestBody EntrevistaRequest request,
                                                Authentication autenticacao) {
        return selecaoService.marcarEntrevista(id, request, autenticacao);
    }

    @PostMapping("/candidaturas/{id}/nao-selecionar")
    @PreAuthorize("hasRole('EMPRESA')")
    public CandidaturaResponse naoSelecionar(@PathVariable Long id,
                                             @Valid @RequestBody(required = false) DecisaoRequest request,
                                             Authentication autenticacao) {
        return selecaoService.naoSelecionar(id, request, autenticacao);
    }

    /** Aprova com prazo de resposta (opcional; por omissão 5 dias). */
    @PostMapping("/candidaturas/{id}/aprovar")
    @PreAuthorize("hasRole('EMPRESA')")
    public CandidaturaResponse aprovar(@PathVariable Long id,
                                       @Valid @RequestBody(required = false) AprovarRequest request,
                                       Authentication autenticacao) {
        return selecaoService.aprovar(id, request, autenticacao);
    }

    @PostMapping("/candidaturas/{id}/reprovar")
    @PreAuthorize("hasRole('EMPRESA')")
    public CandidaturaResponse reprovar(@PathVariable Long id,
                                        @Valid @RequestBody(required = false) DecisaoRequest request,
                                        Authentication autenticacao) {
        return selecaoService.reprovar(id, request, autenticacao);
    }

    @PostMapping("/vagas/{vagaId}/candidaturas")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ESTUDANTE')")
    public CandidaturaResponse candidatar(@PathVariable Long vagaId,
                                          @Valid @RequestBody(required = false) CandidatarRequest request,
                                          Authentication autenticacao) {
        return candidaturaService.candidatar(vagaId,
                request == null ? new CandidatarRequest(null) : request, autenticacao);
    }
}
