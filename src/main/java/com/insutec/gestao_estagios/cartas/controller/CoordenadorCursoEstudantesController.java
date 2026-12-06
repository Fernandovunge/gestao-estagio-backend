package com.insutec.gestao_estagios.cartas.controller;

import com.insutec.gestao_estagios.cartas.dto.PedidoCartaResponse;
import com.insutec.gestao_estagios.cartas.dto.ResumosConsulta.CandidaturaResumo;
import com.insutec.gestao_estagios.cartas.dto.ResumosConsulta.EstagioResumo;
import com.insutec.gestao_estagios.cartas.service.ConsultaCoordenadorCursoService;
import com.insutec.gestao_estagios.documentos.dto.DocumentoSituacaoResponse;
import com.insutec.gestao_estagios.estudantes.dto.EstudanteResponse;
import com.insutec.gestao_estagios.estudantes.dto.PerfilEstudanteResponse;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Consulta só de leitura dos estudantes dos cursos do coordenador de curso. Só GET: este papel não escreve aqui. */
@RestController
@RequestMapping("/api/coordenador-curso/estudantes")
@PreAuthorize("hasRole('COORDENADOR_CURSO')")
public class CoordenadorCursoEstudantesController {

    private final ConsultaCoordenadorCursoService servico;

    public CoordenadorCursoEstudantesController(ConsultaCoordenadorCursoService servico) {
        this.servico = servico;
    }

    @GetMapping
    public Page<EstudanteResponse> listar(@RequestParam(required = false) String termo,
                                          @PageableDefault(size = 10, sort = "numeroEstudante") Pageable pageable, Authentication autor) {
        return servico.listar(termo, pageable, autor);
    }

    @GetMapping("/{id}")
    public EstudanteResponse obter(@PathVariable Long id, Authentication autor) {
        return servico.obter(id, autor);
    }

    @GetMapping("/{id}/perfil")
    public PerfilEstudanteResponse perfil(@PathVariable Long id, Authentication autor) {
        return servico.perfil(id, autor);
    }

    @GetMapping("/{id}/cv")
    public ResponseEntity<Resource> cv(@PathVariable Long id, Authentication autor) {
        return servico.cv(id, autor);
    }

    @GetMapping("/{id}/documentos")
    public List<DocumentoSituacaoResponse> documentos(@PathVariable Long id, Authentication autor) {
        return servico.documentos(id, autor);
    }

    @GetMapping("/{id}/documentos/{documentoId}/ficheiro")
    public ResponseEntity<Resource> documento(@PathVariable Long id, @PathVariable Long documentoId, Authentication autor) {
        return servico.documento(id, documentoId, autor);
    }

    @GetMapping("/{id}/estagios")
    public List<EstagioResumo> estagios(@PathVariable Long id, Authentication autor) {
        return servico.estagios(id, autor);
    }

    @GetMapping("/{id}/candidaturas")
    public List<CandidaturaResumo> candidaturas(@PathVariable Long id, Authentication autor) {
        return servico.candidaturas(id, autor);
    }

    @GetMapping("/{id}/cartas")
    public List<PedidoCartaResponse> cartas(@PathVariable Long id, Authentication autor) {
        return servico.cartas(id, autor);
    }
}
