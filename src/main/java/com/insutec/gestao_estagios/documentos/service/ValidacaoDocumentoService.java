package com.insutec.gestao_estagios.documentos.service;

import com.insutec.gestao_estagios.documentos.eventos.DocumentosAvaliados;
import org.springframework.context.ApplicationEventPublisher;
import com.insutec.gestao_estagios.documentos.dto.DocumentoPendenteResponse;
import com.insutec.gestao_estagios.documentos.dto.DocumentoResponse;
import com.insutec.gestao_estagios.documentos.dto.RejeitarDocumentoRequest;
import com.insutec.gestao_estagios.documentos.dto.ResultadoLoteResponse;
import com.insutec.gestao_estagios.documentos.dto.ValidarLoteRequest;
import com.insutec.gestao_estagios.documentos.entity.DocumentoEstudante;
import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
import com.insutec.gestao_estagios.documentos.entity.OrigemValidacao;
import com.insutec.gestao_estagios.documentos.repository.DocumentoEstudanteRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.RespostaFicheiro;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Validação manual dos documentos pela coordenação. */
@Service
public class ValidacaoDocumentoService {

    private static final String SUBSTITUIDO =
            "O documento foi substituído entretanto. Abra-o novamente.";

    private final DocumentoEstudanteRepository documentoRepository;
    private final ContaService contaService;
    private final UsuarioAtual usuarioAtual;
    private final ArmazenamentoFicheiros armazenamento;
    private final ApplicationEventPublisher eventos;

    public ValidacaoDocumentoService(DocumentoEstudanteRepository documentoRepository,
                                     ContaService contaService,
                                     UsuarioAtual usuarioAtual,
                                     ArmazenamentoFicheiros armazenamento,
                                     ApplicationEventPublisher eventos) {
        this.eventos = eventos;
        this.documentoRepository = documentoRepository;
        this.contaService = contaService;
        this.usuarioAtual = usuarioAtual;
        this.armazenamento = armazenamento;
    }

    /** Fila de pendentes, mais antigos primeiro. tipoId null = todos os tipos. */
    @Transactional(readOnly = true)
    public Page<DocumentoPendenteResponse> pendentes(Long tipoId, Pageable pageable, Authentication autor) {
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        return documentoRepository.fila(EstadoDocumento.PENDENTE, instituicaoId, tipoId, pageable)
                .map(DocumentoPendenteResponse::de);
    }

    @Transactional
    public ResultadoLoteResponse validarLote(ValidarLoteRequest request, Authentication autor) {
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        Usuario validador = usuarioAtual.usuario(autor);
        Instant agora = Instant.now();

        List<Long> validadosIds = new ArrayList<>();
        List<ResultadoLoteResponse.Ignorado> ignorados = new ArrayList<>();

        // Um pedido por documento (IDs repetidos contam uma vez).
        Map<Long, Long> ficheiroVisto = new LinkedHashMap<>();
        request.documentos().forEach(item -> ficheiroVisto.putIfAbsent(item.id(), item.ficheiroId()));

        for (Map.Entry<Long, Long> item : ficheiroVisto.entrySet()) {
            Long id = item.getKey();
            Optional<DocumentoEstudante> encontrado = daInstituicao(id, instituicaoId);
            if (encontrado.isEmpty()) {
                ignorados.add(new ResultadoLoteResponse.Ignorado(id, "Documento não encontrado."));
                continue;
            }

            DocumentoEstudante documento = encontrado.get();
            if (!documento.getFicheiro().getId().equals(item.getValue())) {
                ignorados.add(new ResultadoLoteResponse.Ignorado(id, SUBSTITUIDO));
                continue;
            }
            switch (documento.getEstado()) {
                case VALIDADO -> ignorados.add(
                        new ResultadoLoteResponse.Ignorado(id, "O documento já está validado."));
                case REJEITADO -> ignorados.add(
                        new ResultadoLoteResponse.Ignorado(id, "O documento está rejeitado."));
                case PENDENTE -> {
                    documento.setEstado(EstadoDocumento.VALIDADO);
                    documento.setMotivoRejeicao(null);
                    registarDecisao(documento, validador, agora);
                    validadosIds.add(id);
                }
            }
        }

        if (!validadosIds.isEmpty()) {
            eventos.publishEvent(new DocumentosAvaliados(List.copyOf(validadosIds), true, validador.getId()));
        }
        return new ResultadoLoteResponse(validadosIds.size(), List.copyOf(ignorados));
    }

    /**
     * Rejeita um documento. Também serve para reabrir um documento já
     * validado, para que o estudante o possa substituir.
     */
    @Transactional
    public DocumentoResponse rejeitar(Long id, RejeitarDocumentoRequest request, Authentication autor) {
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        DocumentoEstudante documento = daInstituicao(id, instituicaoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Documento não encontrado."));
        if (!documento.getFicheiro().getId().equals(request.ficheiroId())) {
            throw new RegraNegocioException(SUBSTITUIDO);
        }

        documento.setEstado(EstadoDocumento.REJEITADO);
        documento.setMotivoRejeicao(request.motivo().trim());
        Usuario quem = usuarioAtual.usuario(autor);
        registarDecisao(documento, quem, Instant.now());
        DocumentoEstudante gravado = documentoRepository.save(documento);
        eventos.publishEvent(new DocumentosAvaliados(List.of(documento.getId()), false, quem.getId()));
        return DocumentoResponse.de(gravado);
    }

    @Transactional(readOnly = true)
    public ResponseEntity<Resource> descarregar(Long documentoId, Authentication autor) {
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        DocumentoEstudante documento = daInstituicao(documentoId, instituicaoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Documento não encontrado."));
        return RespostaFicheiro.pdf(documento.getFicheiro(), armazenamento.ler(documento.getFicheiro()));
    }

    private Optional<DocumentoEstudante> daInstituicao(Long id, Long instituicaoId) {
        return documentoRepository.findById(id)
                .filter(d -> d.getTipoDocumento().getInstituicao().getId().equals(instituicaoId));
    }

    private static void registarDecisao(DocumentoEstudante documento, Usuario autor, Instant quando) {
        documento.setValidadoPor(autor);
        documento.setValidadoEm(quando);
        documento.setOrigemValidacao(OrigemValidacao.MANUAL);
    }
}
