package com.insutec.gestao_estagios.documentos.service;

import com.insutec.gestao_estagios.documentos.dto.DocumentoResponse;
import com.insutec.gestao_estagios.documentos.dto.DocumentoSituacaoResponse;
import com.insutec.gestao_estagios.documentos.entity.DocumentoEstudante;
import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
import com.insutec.gestao_estagios.documentos.entity.TipoDocumento;
import com.insutec.gestao_estagios.documentos.entity.DocumentoOcorrencia;
import com.insutec.gestao_estagios.documentos.entity.OrigemDocumento;
import com.insutec.gestao_estagios.documentos.entity.OrigemValidacao;
import com.insutec.gestao_estagios.documentos.entity.TipoOcorrencia;
import com.insutec.gestao_estagios.documentos.repository.DocumentoOcorrenciaRepository;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.documentos.repository.DocumentoEstudanteRepository;
import com.insutec.gestao_estagios.documentos.repository.TipoDocumentoRepository;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.estudantes.service.EstudanteAtual;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import com.insutec.gestao_estagios.shared.armazenamento.RespostaFicheiro;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Documentos enviados pelo próprio estudante (um por tipo). */
@Service
public class DocumentoEstudanteService {

    private static final String PASTA = "documentos";

    private final DocumentoEstudanteRepository documentoRepository;
    private final TipoDocumentoRepository tipoRepository;
    private final EstudanteAtual estudanteAtual;
    private final EstudanteRepository estudanteRepository;
    private final ArmazenamentoFicheiros armazenamento;
    private final EstagioRepository estagioRepository;
    private final DocumentoOcorrenciaRepository ocorrenciaRepository;

    public DocumentoEstudanteService(DocumentoEstudanteRepository documentoRepository,
                                     TipoDocumentoRepository tipoRepository,
                                     EstudanteAtual estudanteAtual,
                                     EstudanteRepository estudanteRepository,
                                     ArmazenamentoFicheiros armazenamento,
                                     EstagioRepository estagioRepository,
                                     DocumentoOcorrenciaRepository ocorrenciaRepository) {
        this.documentoRepository = documentoRepository;
        this.tipoRepository = tipoRepository;
        this.estudanteAtual = estudanteAtual;
        this.estudanteRepository = estudanteRepository;
        this.armazenamento = armazenamento;
        this.estagioRepository = estagioRepository;
        this.ocorrenciaRepository = ocorrenciaRepository;
    }

    @Transactional(readOnly = true)
    public List<DocumentoSituacaoResponse> listarMeus(Authentication autenticacao) {
        return situacaoPorTipo(estudanteAtual.obter(autenticacao));
    }

    @Transactional(readOnly = true)
    public List<DocumentoSituacaoResponse> listarDoEstudante(Long estudanteId) {
        Estudante estudante = estudanteRepository.findById(estudanteId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Estudante não encontrado."));
        return situacaoPorTipo(estudante);
    }

    /**
     * Envia ou substitui o documento de um tipo. Substituir volta a
     * PENDENTE e limpa a validação. Um documento VALIDADO pela coordenação não muda.
     * Num tipo sem validação o documento fica logo VALIDADO (dispensado) e pode ser trocado
     * até o estudante ter um estágio. Os tipos do INSUTEC só a coordenação os carrega.
     */
    @Transactional
    public DocumentoResponse enviar(Authentication autenticacao, Long tipoId, MultipartFile ficheiro) {
        Estudante estudante = estudanteAtual.obter(autenticacao);
        TipoDocumento tipo = tipoAtivo(tipoId, estudante);
        garantirQueNaoEInstitucional(tipo);

        DocumentoEstudante documento = documentoRepository
                .findByEstudante_IdAndTipoDocumento_Id(estudante.getId(), tipoId)
                .orElse(null);
        if (documento != null) {
            garantirQuePodeAlterar(documento, estudante);
        }

        Ficheiro novo = armazenamento.guardarPdf(ficheiro, PASTA, estudante.getUsuario());
        Ficheiro anterior = null;

        if (documento == null) {
            documento = new DocumentoEstudante();
            documento.setEstudante(estudante);
            documento.setTipoDocumento(tipo);
        } else {
            anterior = documento.getFicheiro();
        }

        documento.setFicheiro(novo);
        documento.setEstado(EstadoDocumento.PENDENTE);
        documento.setSubmetidoEm(Instant.now());
        limparValidacao(documento);
        if (!Boolean.TRUE.equals(tipo.getExigeValidacao())) {
            documento.setEstado(EstadoDocumento.VALIDADO);
            documento.setOrigemValidacao(OrigemValidacao.DISPENSADA);
            documento.setValidadoEm(documento.getSubmetidoEm());
        }

        DocumentoEstudante guardado = documentoRepository.save(documento);
        if (anterior != null) {
            armazenamento.apagar(anterior);
        }
        return DocumentoResponse.de(guardado);
    }

    @Transactional
    public void apagar(Authentication autenticacao, Long tipoId) {
        DocumentoEstudante documento = meuDocumento(autenticacao, tipoId);
        garantirQueNaoEInstitucional(documento.getTipoDocumento());
        garantirQuePodeAlterar(documento, documento.getEstudante());

        Ficheiro ficheiro = documento.getFicheiro();
        documentoRepository.delete(documento);
        armazenamento.apagar(ficheiro);
    }

    /** O estudante confirma e submete um documento do INSUTEC que a coordenação carregou. */
    @Transactional
    public DocumentoResponse confirmar(Authentication autenticacao, Long tipoId, Long ficheiroId) {
        DocumentoEstudante documento = aEsperaDeConfirmacao(autenticacao, tipoId, ficheiroId);
        documento.setEstado(EstadoDocumento.VALIDADO);
        documento.setOrigemValidacao(OrigemValidacao.ESTUDANTE);
        documento.setValidadoPor(documento.getEstudante().getUsuario());
        documento.setValidadoEm(Instant.now());
        ocorrenciaRepository.save(new DocumentoOcorrencia(documento, TipoOcorrencia.CONFIRMADO, null,
                documento.getEstudante().getUsuario()));
        return DocumentoResponse.de(documentoRepository.save(documento));
    }

    /** O estudante diz o que está errado num documento do INSUTEC; a coordenação terá de o substituir. */
    @Transactional
    public DocumentoResponse relatar(Authentication autenticacao, Long tipoId, Long ficheiroId, String mensagem) {
        DocumentoEstudante documento = aEsperaDeConfirmacao(autenticacao, tipoId, ficheiroId);
        String texto = mensagem.trim();
        documento.setEstado(EstadoDocumento.CONTESTADO);
        documento.setMensagemEstudante(texto);
        documento.setContestadoEm(Instant.now());
        ocorrenciaRepository.save(new DocumentoOcorrencia(documento, TipoOcorrencia.CONTESTADO, texto,
                documento.getEstudante().getUsuario()));
        return DocumentoResponse.de(documentoRepository.save(documento));
    }

    /** ficheiroId = o PDF que o estudante abriu: se a coordenação o substituiu entretanto, não se aplica. */
    private DocumentoEstudante aEsperaDeConfirmacao(Authentication autenticacao, Long tipoId, Long ficheiroId) {
        DocumentoEstudante documento = meuDocumento(autenticacao, tipoId);
        if (documento.getTipoDocumento().getOrigem() != OrigemDocumento.INSTITUICAO
                || documento.getEstado() != EstadoDocumento.POR_CONFIRMAR) {
            throw new RegraNegocioException("Este documento não está à espera da sua confirmação.");
        }
        if (!documento.getFicheiro().getId().equals(ficheiroId)) {
            throw new RegraNegocioException("O documento foi substituído entretanto. Abra-o novamente.");
        }
        return documento;
    }

    @Transactional(readOnly = true)
    public ResponseEntity<Resource> descarregarMeu(Authentication autenticacao, Long tipoId) {
        Ficheiro ficheiro = meuDocumento(autenticacao, tipoId).getFicheiro();
        return RespostaFicheiro.pdf(ficheiro, armazenamento.ler(ficheiro));
    }

    private List<DocumentoSituacaoResponse> situacaoPorTipo(Estudante estudante) {
        Map<Long, DocumentoEstudante> porTipo = documentoRepository.findByEstudante_Id(estudante.getId())
                .stream()
                .collect(Collectors.toMap(d -> d.getTipoDocumento().getId(), Function.identity()));

        return tipoRepository.findByInstituicao_IdAndAtivoTrueOrderByNome(estudante.getInstituicao().getId())
                .stream()
                .map(tipo -> new DocumentoSituacaoResponse(
                        tipo.getId(), tipo.getNome(), tipo.getDescricao(),
                        Boolean.TRUE.equals(tipo.getObrigatorio()),
                        DocumentoResponse.de(porTipo.get(tipo.getId())),
                        tipo.getOrigem(),
                        Boolean.TRUE.equals(tipo.getExigeValidacao())))
                .toList();
    }

    private DocumentoEstudante meuDocumento(Authentication autenticacao, Long tipoId) {
        Estudante estudante = estudanteAtual.obter(autenticacao);
        return documentoRepository.findByEstudante_IdAndTipoDocumento_Id(estudante.getId(), tipoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Documento não encontrado."));
    }

    private TipoDocumento tipoAtivo(Long tipoId, Estudante estudante) {
        return tipoRepository.findByIdAndInstituicao_Id(tipoId, estudante.getInstituicao().getId())
                .filter(t -> Boolean.TRUE.equals(t.getAtivo()))
                .orElseThrow(() -> new RegraNegocioException(
                        "O tipo de documento não existe ou está inativo."));
    }

    private static void garantirQueNaoEInstitucional(TipoDocumento tipo) {
        if (tipo.getOrigem() == OrigemDocumento.INSTITUICAO) {
            throw new RegraNegocioException(
                    "Este documento é emitido pelo INSUTEC e só a coordenação o pode alterar.");
        }
    }

    /**
     * Validado pela coordenação: não muda. Num tipo sem validação o estudante pode trocar o documento,
     * mas não depois de ter um estágio (que não tenha sido interrompido).
     */
    private void garantirQuePodeAlterar(DocumentoEstudante documento, Estudante estudante) {
        if (!Boolean.TRUE.equals(documento.getTipoDocumento().getExigeValidacao())) {
            if (estagioRepository.existsByEstudante_IdAndEstadoNot(estudante.getId(), EstadoEstagio.INTERROMPIDO)) {
                throw new RegraNegocioException("Já tem um estágio; contacte a coordenação para alterar este documento.");
            }
            return;
        }
        if (documento.getEstado() == EstadoDocumento.VALIDADO) {
            throw new RegraNegocioException(
                    "Este documento já foi validado e não pode ser alterado. Contacte a coordenação.");
        }
    }

    private static void limparValidacao(DocumentoEstudante documento) {
        documento.setMotivoRejeicao(null);
        documento.setValidadoPor(null);
        documento.setValidadoEm(null);
        documento.setOrigemValidacao(null);
        documento.setVerificacaoAutoResultado(null);
        documento.setVerificacaoAutoConfianca(null);
        documento.setVerificacaoAutoDetalhes(null);
        documento.setVerificacaoAutoEm(null);
    }
}
