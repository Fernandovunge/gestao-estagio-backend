package com.insutec.gestao_estagios.documentos.service;

import com.insutec.gestao_estagios.documentos.dto.DocumentoResponse;
import com.insutec.gestao_estagios.documentos.dto.DocumentoSituacaoResponse;
import com.insutec.gestao_estagios.documentos.entity.DocumentoEstudante;
import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
import com.insutec.gestao_estagios.documentos.entity.AplicaA;
import com.insutec.gestao_estagios.documentos.entity.TipoDocumento;
import com.insutec.gestao_estagios.documentos.entity.OrigemValidacao;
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
    private final FaseEstudante faseEstudante;

    public DocumentoEstudanteService(DocumentoEstudanteRepository documentoRepository,
                                     TipoDocumentoRepository tipoRepository,
                                     EstudanteAtual estudanteAtual,
                                     EstudanteRepository estudanteRepository,
                                     ArmazenamentoFicheiros armazenamento,
                                     EstagioRepository estagioRepository,
                                     FaseEstudante faseEstudante) {
        this.faseEstudante = faseEstudante;
        this.documentoRepository = documentoRepository;
        this.tipoRepository = tipoRepository;
        this.estudanteAtual = estudanteAtual;
        this.estudanteRepository = estudanteRepository;
        this.armazenamento = armazenamento;
        this.estagioRepository = estagioRepository;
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
     * até o estudante ter um estágio. As declarações do INSUTEC são tipos sem validação.
     */
    @Transactional
    public DocumentoResponse enviar(Authentication autenticacao, Long tipoId, MultipartFile ficheiro) {
        Estudante estudante = estudanteAtual.obter(autenticacao);
        TipoDocumento tipo = tipoAtivo(tipoId, estudante);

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
        garantirQuePodeAlterar(documento, documento.getEstudante());

        Ficheiro ficheiro = documento.getFicheiro();
        documentoRepository.delete(documento);
        armazenamento.apagar(ficheiro);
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
        List<TipoDocumento> tipos = tipoRepository.findByInstituicao_IdAndAtivoTrueOrderByNome(estudante.getInstituicao().getId());
        // A fase só se consulta se algum obrigatório não for para todos.
        FaseEstudante.Fase fase = tipos.stream().anyMatch(DocumentoEstudanteService::dependeDaFase)
                ? faseEstudante.de(estudante.getId()) : null;

        return tipos.stream()
                // Um obrigatório que não se aplica à fase do estudante sai da lista, salvo se já o entregou.
                .filter(tipo -> !dependeDaFase(tipo) || porTipo.containsKey(tipo.getId()) || tipo.getAplicaA().aplica(fase))
                .map(tipo -> new DocumentoSituacaoResponse(
                        tipo.getId(), tipo.getNome(), tipo.getDescricao(),
                        // Já entregue mas fora da sua fase: continua visível, mas deixa de ser pedido.
                        Boolean.TRUE.equals(tipo.getObrigatorio()) && (!dependeDaFase(tipo) || tipo.getAplicaA().aplica(fase)),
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

    private static boolean dependeDaFase(TipoDocumento tipo) {
        return Boolean.TRUE.equals(tipo.getObrigatorio()) && tipo.getAplicaA() != AplicaA.TODOS;
    }
}
