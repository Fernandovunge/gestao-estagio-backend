package com.insutec.gestao_estagios.documentos.controller;

import com.insutec.gestao_estagios.documentos.dto.DocumentoContestadoResponse;
import com.insutec.gestao_estagios.documentos.dto.DocumentoResponse;
import com.insutec.gestao_estagios.documentos.dto.EstudanteSemDocumentoResponse;
import com.insutec.gestao_estagios.documentos.dto.OcorrenciaResponse;
import com.insutec.gestao_estagios.documentos.dto.ResultadoCarregamentoResponse;
import com.insutec.gestao_estagios.documentos.dto.SimularCarregamentoRequest;
import com.insutec.gestao_estagios.documentos.service.CarregamentoDocumentoService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** Declarações emitidas pelo INSUTEC: a coordenação carrega-as e trata as inconsistências. */
@RestController
@RequestMapping("/api")
@PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
public class CarregamentoDocumentoController {

    private final CarregamentoDocumentoService carregamento;

    public CarregamentoDocumentoController(CarregamentoDocumentoService carregamento) {
        this.carregamento = carregamento;
    }

    /** Carrega (ou substitui) a declaração de um estudante. Campo multipart: "ficheiro". */
    @PostMapping(value = "/estudantes/{id}/documentos/{tipoId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentoResponse carregarUm(@PathVariable Long id, @PathVariable Long tipoId,
                                       @RequestParam("ficheiro") MultipartFile ficheiro, Authentication autor) {
        return carregamento.carregarUm(autor, id, tipoId, ficheiro);
    }

    /** Confere a correspondência ficheiro → estudante pelos nomes, sem gravar. */
    @PostMapping("/tipos-documento/{tipoId}/carregamento/simular")
    public ResultadoCarregamentoResponse simular(@PathVariable Long tipoId,
                                                 @Valid @RequestBody SimularCarregamentoRequest request,
                                                 Authentication autor) {
        return carregamento.simular(autor, tipoId, request.nomes());
    }

    /** Grava até 10 declarações de uma vez. Campo multipart: "ficheiros" (repetido). */
    @PostMapping(value = "/tipos-documento/{tipoId}/carregamento", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResultadoCarregamentoResponse carregarLote(@PathVariable Long tipoId,
                                                      @RequestParam("ficheiros") List<MultipartFile> ficheiros,
                                                      Authentication autor) {
        return carregamento.carregarLote(autor, tipoId, ficheiros);
    }

    @GetMapping("/tipos-documento/{tipoId}/em-falta")
    public Page<EstudanteSemDocumentoResponse> emFalta(@PathVariable Long tipoId,
                                                       @PageableDefault(size = 20) Pageable pageable,
                                                       Authentication autor) {
        return carregamento.emFalta(autor, tipoId, pageable);
    }

    @GetMapping("/documentos/contestados")
    public Page<DocumentoContestadoResponse> contestados(@PageableDefault(size = 20) Pageable pageable,
                                                         Authentication autor) {
        return carregamento.contestados(autor, pageable);
    }

    @GetMapping("/documentos/{id}/ocorrencias")
    public List<OcorrenciaResponse> ocorrencias(@PathVariable Long id, Authentication autor) {
        return carregamento.ocorrencias(autor, id);
    }
}
