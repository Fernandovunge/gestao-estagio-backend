
package com.insutec.gestao_estagios.estudantes.controller;

import com.insutec.gestao_estagios.notificacao.service.EntregaCredenciais;
import com.insutec.gestao_estagios.estudantes.dto.AtualizarEstudanteRequest;
import com.insutec.gestao_estagios.estudantes.dto.AtualizarPerfilRequest;
import com.insutec.gestao_estagios.estudantes.dto.PerfilEstudanteResponse;
import com.insutec.gestao_estagios.estudantes.dto.CompetenciaNivelResponse;
import com.insutec.gestao_estagios.estudantes.dto.SubstituirCompetenciasRequest;
import com.insutec.gestao_estagios.estudantes.dto.EstudanteRegistadoResponse;
import com.insutec.gestao_estagios.estudantes.dto.EstudanteResponse;
import com.insutec.gestao_estagios.estudantes.dto.ResgistroEstudanteRequest;
import com.insutec.gestao_estagios.estudantes.service.CvService;
import com.insutec.gestao_estagios.estudantes.service.EstudanteCompetenciaService;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import com.insutec.gestao_estagios.estudantes.service.EstudanteService;
import com.insutec.gestao_estagios.estudantes.service.PerfilEstudanteService;
import com.insutec.gestao_estagios.estudantes.dto.CvEnviadoResponse;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/estudantes")
public class EstudanteController {

    private final EntregaCredenciais entrega;

    private final EstudanteService estudanteService;
    private final EstudanteCompetenciaService competenciaService;
    private final CvService cvService;
    private final PerfilEstudanteService perfilService;

    public EstudanteController(EntregaCredenciais entrega, EstudanteService estudanteService,
                               EstudanteCompetenciaService competenciaService,
                               CvService cvService,
                               PerfilEstudanteService perfilService) {
        this.entrega = entrega;
        this.estudanteService = estudanteService;
        this.competenciaService = competenciaService;
        this.cvService = cvService;
        this.perfilService = perfilService;
    }

    @PreAuthorize("hasRole('ESTUDANTE')")
    @GetMapping("/me/perfil")
    public PerfilEstudanteResponse obterMeuPerfil(Authentication autenticacao) {
        return perfilService.obterMeu(autenticacao);
    }

    @PreAuthorize("hasRole('ESTUDANTE')")
    @PutMapping("/me/perfil")
    public PerfilEstudanteResponse atualizarMeuPerfil(@Valid @RequestBody AtualizarPerfilRequest request,
                                                      Authentication autenticacao) {
        return perfilService.atualizarMeu(autenticacao, request);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO', 'ORIENTADOR')")
    @GetMapping("/{id}/perfil")
    public PerfilEstudanteResponse obterPerfilDoEstudante(@PathVariable Long id) {
        return perfilService.obterDoEstudante(id);
    }

    // =========================================================
    // Área do próprio estudante (/me)
    // =========================================================

    /** Substitui a lista de competências do estudante autenticado. */
    @PreAuthorize("hasRole('ESTUDANTE')")
    @PutMapping("/me/competencias")
    public List<CompetenciaNivelResponse> substituirCompetencias(
            @Valid @RequestBody SubstituirCompetenciasRequest request,
            Authentication autenticacao) {
        return competenciaService.substituirMinhas(autenticacao, request.competencias());
    }

    /** Envia (ou substitui) o CV em PDF. Campo multipart: "ficheiro". */
    @PreAuthorize("hasRole('ESTUDANTE')")
    @PostMapping(value = "/me/cv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public CvEnviadoResponse enviarCv(@RequestParam("ficheiro") MultipartFile ficheiro,
                                     Authentication autenticacao) {
        return cvService.enviar(autenticacao, ficheiro);
    }

    @PreAuthorize("hasRole('ESTUDANTE')")
    @GetMapping("/me/cv")
    public ResponseEntity<Resource> descarregarMeuCv(Authentication autenticacao) {
        return cvService.descarregarMeu(autenticacao);
    }

    @PreAuthorize("hasRole('ESTUDANTE')")
    @DeleteMapping("/me/cv")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void apagarCv(Authentication autenticacao) {
        cvService.apagarMeu(autenticacao);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO', 'ORIENTADOR')")
    @GetMapping("/{id}/cv")
    public ResponseEntity<Resource> descarregarCvDoEstudante(@PathVariable Long id) {
        return cvService.descarregarDoEstudante(id);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    @PostMapping
    public ResponseEntity<EstudanteRegistadoResponse> registarEstudante(
            @Valid @RequestBody ResgistroEstudanteRequest request,
            Authentication autenticacao) {
        EstudanteRegistadoResponse registado =
                estudanteService.registarEstudante(request, autenticacao);
        EstudanteRegistadoResponse resposta = registado.entregue(
                entrega.senha(registado.email(), registado.nomeCompleto(), registado.senhaTemporaria()));
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(resposta);
    }

    /**
     * Atualizar nome, email, curso e ano curricular.
     */
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    @PutMapping("/{id}")
    public EstudanteResponse atualizarEstudante(
            @PathVariable Long id,
            @Valid @RequestBody AtualizarEstudanteRequest request) {
        return estudanteService.atualizarEstudante(id, request);
    }

    /**
     * Listar estudantes com paginação. Filtros opcionais (os que o painel da coordenação abre):
     * curso, só contas ativas, só aptos a candidatar-se e termo (nome ou número).
     */
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    @GetMapping
    public ResponseEntity<Page<EstudanteResponse>> listarEstudantes(
            @RequestParam(required = false) Long cursoId,
            @RequestParam(defaultValue = "false") boolean ativos,
            @RequestParam(defaultValue = "false") boolean aptos,
            @RequestParam(defaultValue = "false") boolean comEstagio,
            @RequestParam(defaultValue = "false") boolean semEstagio,
            @RequestParam(defaultValue = "false") boolean semCandidatura,
            @RequestParam(defaultValue = "false") boolean aCandidatar,
            @RequestParam(defaultValue = "false") boolean doAno,
            @RequestParam(required = false) String termo,
            @PageableDefault(size = 10, sort = "numeroEstudante")
            Pageable pageable,
            Authentication autor) {

        Page<EstudanteResponse> resposta =
                estudanteService.listarFiltrados(cursoId, ativos, aptos, comEstagio, semEstagio, semCandidatura, aCandidatar, doAno, termo,
                        pageable, autor);

        return ResponseEntity.ok(resposta);
    }

    /**
     * Consultar um estudante pelo identificador interno.
     */
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    @GetMapping("/{id}")
    public ResponseEntity<EstudanteResponse> obterEstudantePorId(
            @PathVariable Long id) {

        EstudanteResponse resposta =
                estudanteService.obterPorId(id);

        return ResponseEntity.ok(resposta);
    }

    /**
     * Pesquisar estudantes por número, nome ou e-mail.
     */
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    @GetMapping("/pesquisar")
    public ResponseEntity<Page<EstudanteResponse>> pesquisarEstudantes(
            @RequestParam String termo,
            @PageableDefault(size = 10, sort = "numeroEstudante")
            Pageable pageable) {

        Page<EstudanteResponse> resposta =
                estudanteService.pesquisarEstudantes(termo, pageable);

        return ResponseEntity.ok(resposta);
    }
    /**
     * Activar a conta de um estudante.
     */
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    @PatchMapping("/{id}/ativar")
    public ResponseEntity<EstudanteResponse> ativarConta(
            @PathVariable Long id) {

        EstudanteResponse resposta =
                estudanteService.ativarConta(id);

        return ResponseEntity.ok(resposta);
    }

    /**
     * Desactivar a conta de um estudante.
     */
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    @PatchMapping("/{id}/desativar")
    public ResponseEntity<EstudanteResponse> desativarConta(
            @PathVariable Long id) {

        EstudanteResponse resposta =
                estudanteService.desativarConta(id);

        return ResponseEntity.ok(resposta);
    }
}
