package com.insutec.gestao_estagios.documentos.service;

import com.insutec.gestao_estagios.documentos.dto.DocumentoContestadoResponse;
import com.insutec.gestao_estagios.documentos.dto.DocumentoResponse;
import com.insutec.gestao_estagios.documentos.dto.EstudanteSemDocumentoResponse;
import com.insutec.gestao_estagios.documentos.dto.OcorrenciaResponse;
import com.insutec.gestao_estagios.documentos.dto.ResultadoCarregamentoResponse;
import com.insutec.gestao_estagios.documentos.dto.ResultadoCarregamentoResponse.Associado;
import com.insutec.gestao_estagios.documentos.dto.ResultadoCarregamentoResponse.Invalido;
import com.insutec.gestao_estagios.documentos.entity.DocumentoEstudante;
import com.insutec.gestao_estagios.documentos.entity.DocumentoOcorrencia;
import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
import com.insutec.gestao_estagios.documentos.entity.OrigemDocumento;
import com.insutec.gestao_estagios.documentos.entity.TipoDocumento;
import com.insutec.gestao_estagios.documentos.entity.TipoOcorrencia;
import com.insutec.gestao_estagios.documentos.repository.DocumentoEstudanteRepository;
import com.insutec.gestao_estagios.documentos.repository.DocumentoOcorrenciaRepository;
import com.insutec.gestao_estagios.documentos.repository.TipoDocumentoRepository;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * A coordenação carrega as declarações emitidas pelo INSUTEC (uma a uma ou em lote, associando o ficheiro
 * ao nº de estudante pelo nome) e trata as inconsistências que os estudantes relatam.
 */
@Service
public class CarregamentoDocumentoService {

    static final int MAX_NOMES = 200;
    static final int MAX_FICHEIROS_POR_PEDIDO = 10;
    private static final String PASTA = "documentos";

    private final DocumentoEstudanteRepository documentoRepository;
    private final TipoDocumentoRepository tipoRepository;
    private final EstudanteRepository estudanteRepository;
    private final DocumentoOcorrenciaRepository ocorrenciaRepository;
    private final ContaService contaService;
    private final UsuarioAtual usuarioAtual;
    private final ArmazenamentoFicheiros armazenamento;
    private final TransactionTemplate transacao;

    public CarregamentoDocumentoService(DocumentoEstudanteRepository documentoRepository,
                                        TipoDocumentoRepository tipoRepository,
                                        EstudanteRepository estudanteRepository,
                                        DocumentoOcorrenciaRepository ocorrenciaRepository,
                                        ContaService contaService,
                                        UsuarioAtual usuarioAtual,
                                        ArmazenamentoFicheiros armazenamento,
                                        TransactionTemplate transacao) {
        this.documentoRepository = documentoRepository;
        this.tipoRepository = tipoRepository;
        this.estudanteRepository = estudanteRepository;
        this.ocorrenciaRepository = ocorrenciaRepository;
        this.contaService = contaService;
        this.usuarioAtual = usuarioAtual;
        this.armazenamento = armazenamento;
        this.transacao = transacao;
    }

    /** "pasta/ inf2026a01 .PDF" → "INF2026A01": sem caminho, sem extensão, sem espaços, em maiúsculas. */
    static String numeroDoFicheiro(String nomeOriginal) {
        String nome = nomeOriginal == null ? "" : nomeOriginal;
        nome = nome.substring(Math.max(nome.lastIndexOf('/'), nome.lastIndexOf('\\')) + 1);
        nome = nome.replaceAll("\\s+", "");
        if (nome.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            nome = nome.substring(0, nome.length() - 4);
        }
        return nome.toUpperCase(Locale.ROOT);
    }

    @Transactional
    public DocumentoResponse carregarUm(Authentication autor, Long estudanteId, Long tipoId, MultipartFile ficheiro) {
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        TipoDocumento tipo = tipoInstitucional(tipoId, instituicaoId);
        Estudante estudante = estudanteRepository.findById(estudanteId)
                .filter(e -> e.getInstituicao().getId().equals(instituicaoId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Estudante não encontrado."));
        return DocumentoResponse.de(gravar(estudante, tipo, ficheiro, usuarioAtual.usuario(autor)));
    }

    /** Confere a correspondência pelos nomes, sem gravar nada (a coordenação revê antes de enviar os PDFs). */
    @Transactional(readOnly = true)
    public ResultadoCarregamentoResponse simular(Authentication autor, Long tipoId, List<String> nomes) {
        if (nomes.size() > MAX_NOMES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Pode carregar no máximo " + MAX_NOMES + " ficheiros de cada vez.");
        }
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        TipoDocumento tipo = tipoInstitucional(tipoId, instituicaoId);
        return classificar(nomes, tipo, instituicaoId).resultado(List.of());
    }

    /** Grava os ficheiros associados; cada um na sua transação, para que um erro não impeça os outros. */
    public ResultadoCarregamentoResponse carregarLote(Authentication autor, Long tipoId, List<MultipartFile> ficheiros) {
        if (ficheiros.size() > MAX_FICHEIROS_POR_PEDIDO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Envie no máximo " + MAX_FICHEIROS_POR_PEDIDO + " ficheiros de cada vez.");
        }
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        List<String> nomes = ficheiros.stream().map(MultipartFile::getOriginalFilename).toList();
        // Sem transação à volta do lote (cada ficheiro tem a sua): a leitura precisa de uma sessão própria.
        Classificacao c = transacao.execute(s -> classificar(nomes, tipoInstitucional(tipoId, instituicaoId), instituicaoId));

        List<Associado> gravados = new ArrayList<>();
        List<Invalido> falhados = new ArrayList<>();
        for (Associado a : c.associados) {
            MultipartFile ficheiro = ficheiros.stream()
                    .filter(f -> a.ficheiro().equals(f.getOriginalFilename())).findFirst().orElseThrow();
            try {
                transacao.executeWithoutResult(s -> gravar(estudanteRepository.findById(a.estudanteId()).orElseThrow(),
                        tipoRepository.findByIdAndInstituicao_Id(tipoId, instituicaoId).orElseThrow(), ficheiro,
                        usuarioAtual.usuario(autor)));
                gravados.add(a);
            } catch (RuntimeException e) {
                falhados.add(new Invalido(a.ficheiro(), e instanceof RegraNegocioException
                        ? e.getMessage() : "Não foi possível gravar este ficheiro. Tente novamente."));
            }
        }
        c.associados = gravados;
        return c.resultado(falhados);
    }

    @Transactional(readOnly = true)
    public Page<EstudanteSemDocumentoResponse> emFalta(Authentication autor, Long tipoId, Pageable pageable) {
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        tipoRepository.findByIdAndInstituicao_Id(tipoId, instituicaoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Tipo de documento não encontrado."));
        return estudanteRepository.semDocumentoDoTipo(instituicaoId, tipoId, pageable)
                .map(EstudanteSemDocumentoResponse::de);
    }

    @Transactional(readOnly = true)
    public Page<DocumentoContestadoResponse> contestados(Authentication autor, Pageable pageable) {
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        return documentoRepository.findByEstadoAndTipoDocumento_Instituicao_IdOrderByContestadoEmAscIdAsc(
                EstadoDocumento.CONTESTADO, instituicaoId, pageable).map(DocumentoContestadoResponse::de);
    }

    @Transactional(readOnly = true)
    public List<OcorrenciaResponse> ocorrencias(Authentication autor, Long documentoId) {
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        documentoRepository.findById(documentoId)
                .filter(d -> d.getTipoDocumento().getInstituicao().getId().equals(instituicaoId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Documento não encontrado."));
        return ocorrenciaRepository.findByDocumento_IdOrderByOcorridoEmAsc(documentoId).stream()
                .map(OcorrenciaResponse::de).toList();
    }

    private TipoDocumento tipoInstitucional(Long tipoId, Long instituicaoId) {
        TipoDocumento tipo = tipoRepository.findByIdAndInstituicao_Id(tipoId, instituicaoId)
                .filter(t -> Boolean.TRUE.equals(t.getAtivo()))
                .orElseThrow(() -> new RegraNegocioException("O tipo de documento não existe ou está inativo."));
        if (tipo.getOrigem() != OrigemDocumento.INSTITUICAO) {
            throw new RegraNegocioException("Só se carregam documentos de tipos emitidos pelo INSUTEC.");
        }
        return tipo;
    }

    /** Novo documento ou substituição: fica à espera de o estudante confirmar. */
    private DocumentoEstudante gravar(Estudante estudante, TipoDocumento tipo, MultipartFile ficheiro, Usuario autor) {
        Optional<DocumentoEstudante> existente =
                documentoRepository.findByEstudante_IdAndTipoDocumento_Id(estudante.getId(), tipo.getId());
        Ficheiro novo = armazenamento.guardarPdf(ficheiro, PASTA, estudante.getUsuario());
        DocumentoEstudante documento = existente.orElseGet(() -> {
            DocumentoEstudante d = new DocumentoEstudante();
            d.setEstudante(estudante);
            d.setTipoDocumento(tipo);
            return d;
        });
        Ficheiro anterior = existente.isPresent() ? documento.getFicheiro() : null;
        String mensagemAnterior = documento.getMensagemEstudante();

        documento.setFicheiro(novo);
        documento.setEstado(EstadoDocumento.POR_CONFIRMAR);
        documento.setSubmetidoEm(Instant.now());
        documento.setMotivoRejeicao(null);
        documento.setValidadoPor(null);
        documento.setValidadoEm(null);
        documento.setOrigemValidacao(null);
        documento.setMensagemEstudante(null);
        documento.setContestadoEm(null);

        DocumentoEstudante guardado = documentoRepository.save(documento);
        ocorrenciaRepository.save(new DocumentoOcorrencia(guardado,
                anterior == null ? TipoOcorrencia.CARREGADO : TipoOcorrencia.SUBSTITUIDO, mensagemAnterior, autor));
        if (anterior != null) {
            armazenamento.apagar(anterior);
        }
        return guardado;
    }

    private Classificacao classificar(List<String> nomes, TipoDocumento tipo, Long instituicaoId) {
        Classificacao c = new Classificacao();
        Map<String, List<String>> porNumero = new HashMap<>();
        List<String> ordem = new ArrayList<>();
        for (String nome : nomes) {
            String original = nome == null ? "" : nome;
            if (!original.trim().toLowerCase(Locale.ROOT).endsWith(".pdf")) {
                c.invalidos.add(new Invalido(original, "Só são aceites ficheiros PDF."));
                continue;
            }
            String numero = numeroDoFicheiro(original);
            if (!porNumero.containsKey(numero)) {
                ordem.add(numero);
            }
            porNumero.computeIfAbsent(numero, k -> new ArrayList<>()).add(original);
        }
        for (String numero : ordem) {
            List<String> ficheiros = porNumero.get(numero);
            if (ficheiros.size() > 1) {
                c.repetidos.addAll(ficheiros);
                continue;
            }
            String ficheiro = ficheiros.get(0);
            List<Estudante> encontrados = estudanteRepository.findAllByNumeroEstudanteIgnoreCase(numero).stream()
                    .filter(e -> e.getInstituicao().getId().equals(instituicaoId)).toList();
            // Nenhum, ou dois números que só diferem nas maiúsculas: não se adivinha de quem é.
            Optional<Estudante> estudante = encontrados.size() == 1 ? Optional.of(encontrados.get(0)) : Optional.empty();
            if (estudante.isEmpty()) {
                c.semEstudante.add(ficheiro);
                continue;
            }
            Estudante e = estudante.get();
            boolean substitui = documentoRepository
                    .findByEstudante_IdAndTipoDocumento_Id(e.getId(), tipo.getId()).isPresent();
            c.associados.add(new Associado(ficheiro, e.getId(), e.getUsuario().getNomeCompleto(),
                    e.getNumeroEstudante(), substitui));
        }
        return c;
    }

    private static final class Classificacao {
        List<Associado> associados = new ArrayList<>();
        final List<String> semEstudante = new ArrayList<>();
        final List<String> repetidos = new ArrayList<>();
        final List<Invalido> invalidos = new ArrayList<>();

        ResultadoCarregamentoResponse resultado(List<Invalido> extra) {
            List<Invalido> todos = new ArrayList<>(invalidos);
            todos.addAll(extra);
            return new ResultadoCarregamentoResponse(List.copyOf(associados), List.copyOf(semEstudante),
                    List.copyOf(repetidos), List.copyOf(todos));
        }
    }
}
