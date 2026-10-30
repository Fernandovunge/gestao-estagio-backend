package com.insutec.gestao_estagios.candidaturas.service;

import com.insutec.gestao_estagios.candidaturas.dto.DocumentoVisivelResponse;
import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.documentos.entity.DocumentoEstudante;
import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
import com.insutec.gestao_estagios.documentos.repository.DocumentoEstudanteRepository;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.RespostaFicheiro;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Documentos de um candidato que a empresa pode ver: tipos ativos e
 * marcados como visíveis para a empresa, nunca os rejeitados.
 */
@Service
@Transactional(readOnly = true)
public class DocumentosCandidatoService {

    private final AcessoCandidatura acesso;
    private final DocumentoEstudanteRepository documentoRepository;
    private final ArmazenamentoFicheiros armazenamento;

    public DocumentosCandidatoService(AcessoCandidatura acesso, DocumentoEstudanteRepository documentoRepository,
                                      ArmazenamentoFicheiros armazenamento) {
        this.acesso = acesso;
        this.documentoRepository = documentoRepository;
        this.armazenamento = armazenamento;
    }

    public List<DocumentoVisivelResponse> listar(Long candidaturaId, Authentication autor) {
        Candidatura c = acesso.daEmpresa(candidaturaId, autor);
        return documentoRepository.findByEstudante_Id(c.getEstudante().getId()).stream()
                .filter(DocumentosCandidatoService::visivelParaEmpresa)
                .map(d -> new DocumentoVisivelResponse(d.getId(), d.getTipoDocumento().getNome(),
                        d.getEstado(), d.getSubmetidoEm(), d.getTipoDocumento().getOrigem()))
                .toList();
    }

    public ResponseEntity<Resource> descarregar(Long candidaturaId, Long documentoId, Authentication autor) {
        Candidatura c = acesso.daEmpresa(candidaturaId, autor);
        DocumentoEstudante documento = documentoRepository.findById(documentoId)
                .filter(d -> d.getEstudante().getId().equals(c.getEstudante().getId()))
                .filter(DocumentosCandidatoService::visivelParaEmpresa)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Documento não encontrado."));
        return RespostaFicheiro.pdf(documento.getFicheiro(), armazenamento.ler(documento.getFicheiro()));
    }

    private static boolean visivelParaEmpresa(DocumentoEstudante d) {
        return Boolean.TRUE.equals(d.getTipoDocumento().getAtivo())
                && Boolean.TRUE.equals(d.getTipoDocumento().getVisivelParaEmpresa())
                // Só o que o estudante submeteu: nem rejeitados, nem declarações do INSUTEC por confirmar/contestadas.
                && (d.getEstado() == EstadoDocumento.PENDENTE || d.getEstado() == EstadoDocumento.VALIDADO);
    }
}
