package com.insutec.gestao_estagios.cartas.service;

import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.cartas.dto.PedidoCartaResponse;
import com.insutec.gestao_estagios.cartas.dto.ResumosConsulta.CandidaturaResumo;
import com.insutec.gestao_estagios.cartas.dto.ResumosConsulta.EstagioResumo;
import com.insutec.gestao_estagios.cartas.repository.PedidoCartaRepository;
import com.insutec.gestao_estagios.documentos.dto.DocumentoSituacaoResponse;
import com.insutec.gestao_estagios.documentos.repository.DocumentoEstudanteRepository;
import com.insutec.gestao_estagios.documentos.service.DocumentoEstudanteService;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.estudantes.dto.EstudanteResponse;
import com.insutec.gestao_estagios.estudantes.dto.PerfilEstudanteResponse;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.estudantes.service.CvService;
import com.insutec.gestao_estagios.estudantes.service.EstudanteService;
import com.insutec.gestao_estagios.estudantes.service.PerfilEstudanteService;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.RespostaFicheiro;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/**
 * O coordenador de curso consulta (só leitura) os estudantes dos seus cursos: lista, ficha, perfil, CV, documentos,
 * estágios, candidaturas e cartas (spec 2026-12-06, secção 4). Outro curso → 404.
 */
@Service
public class ConsultaCoordenadorCursoService {

    private final CoordenadorCursoService coordenadores;
    private final EstudanteRepository estudantes;
    private final EstudanteService estudanteService;
    private final PerfilEstudanteService perfis;
    private final CvService cvs;
    private final DocumentoEstudanteService documentos;
    private final DocumentoEstudanteRepository documentoRepository;
    private final EstagioRepository estagios;
    private final CandidaturaRepository candidaturas;
    private final PedidoCartaRepository cartas;
    private final ArmazenamentoFicheiros armazenamento;

    public ConsultaCoordenadorCursoService(CoordenadorCursoService coordenadores, EstudanteRepository estudantes,
                                           EstudanteService estudanteService, PerfilEstudanteService perfis, CvService cvs,
                                           DocumentoEstudanteService documentos, DocumentoEstudanteRepository documentoRepository,
                                           EstagioRepository estagios, CandidaturaRepository candidaturas, PedidoCartaRepository cartas,
                                           ArmazenamentoFicheiros armazenamento) {
        this.coordenadores = coordenadores;
        this.estudantes = estudantes;
        this.estudanteService = estudanteService;
        this.perfis = perfis;
        this.cvs = cvs;
        this.documentos = documentos;
        this.documentoRepository = documentoRepository;
        this.estagios = estagios;
        this.candidaturas = candidaturas;
        this.cartas = cartas;
        this.armazenamento = armazenamento;
    }

    @Transactional(readOnly = true)
    public Page<EstudanteResponse> listar(String termo, Pageable pageable, Authentication autor) {
        Set<Long> cursos = coordenadores.cursosDe(autor);
        if (cursos.isEmpty()) {
            return Page.empty(pageable);
        }
        String t = termo == null ? "" : termo.trim().toLowerCase();
        return estudantes.dosCursos(cursos, t, pageable).map(estudanteService::paraResposta);
    }

    @Transactional(readOnly = true)
    public EstudanteResponse obter(Long id, Authentication autor) {
        return estudanteService.paraResposta(doCurso(id, autor));
    }

    @Transactional(readOnly = true)
    public PerfilEstudanteResponse perfil(Long id, Authentication autor) {
        doCurso(id, autor);
        return perfis.obterDoEstudante(id);
    }

    @Transactional(readOnly = true)
    public ResponseEntity<Resource> cv(Long id, Authentication autor) {
        doCurso(id, autor);
        return cvs.descarregarDoEstudante(id);
    }

    @Transactional(readOnly = true)
    public List<DocumentoSituacaoResponse> documentos(Long id, Authentication autor) {
        doCurso(id, autor);
        return documentos.listarDoEstudante(id);
    }

    @Transactional(readOnly = true)
    public ResponseEntity<Resource> documento(Long estudanteId, Long documentoId, Authentication autor) {
        doCurso(estudanteId, autor);
        var d = documentoRepository.findById(documentoId).filter(x -> x.getEstudante().getId().equals(estudanteId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Documento não encontrado."));
        return RespostaFicheiro.pdf(d.getFicheiro(), armazenamento.ler(d.getFicheiro()));
    }

    @Transactional(readOnly = true)
    public List<EstagioResumo> estagios(Long id, Authentication autor) {
        doCurso(id, autor);
        return estagios.findByEstudante_IdOrderByConfirmadoEmDesc(id).stream()
                .map(e -> new EstagioResumo(e.getId(), e.getEstado().name(), e.getEmpresa().getNome(), e.getDataInicio(), e.getDataFim()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CandidaturaResumo> candidaturas(Long id, Authentication autor) {
        doCurso(id, autor);
        return candidaturas.findByEstudante_IdOrderBySubmetidaEmDesc(id).stream()
                .map(c -> new CandidaturaResumo(c.getId(), c.getVaga().getTitulo(), c.getVaga().getEmpresa().getNome(), c.getEstado().name(),
                        c.getSubmetidaEm())).toList();
    }

    @Transactional(readOnly = true)
    public List<PedidoCartaResponse> cartas(Long id, Authentication autor) {
        doCurso(id, autor);
        return cartas.findByEstudante_IdOrderByCriadoEmDesc(id).stream().map(PedidoCartaResponse::de).toList();
    }

    private Estudante doCurso(Long id, Authentication autor) {
        Set<Long> cursos = coordenadores.cursosDe(autor);
        return estudantes.findById(id).filter(e -> e.getCurso() != null && cursos.contains(e.getCurso().getId()))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Estudante não encontrado."));
    }
}
