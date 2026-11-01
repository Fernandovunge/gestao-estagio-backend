package com.insutec.gestao_estagios.apoio.service;

import com.insutec.gestao_estagios.apoio.dto.DocumentoApoioRequest;
import com.insutec.gestao_estagios.apoio.dto.DocumentoApoioResponse;
import com.insutec.gestao_estagios.apoio.entity.DocumentoApoio;
import com.insutec.gestao_estagios.apoio.repository.DocumentoApoioRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import com.insutec.gestao_estagios.shared.armazenamento.RespostaFicheiro;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/** Documentos de apoio publicados pela coordenação, cada um com os seus destinatários (spec 2026-11-01, Parte 1). */
@Service
public class DocumentoApoioService {

    private static final String PASTA = "apoio";

    private final DocumentoApoioRepository repositorio;
    private final ArmazenamentoFicheiros armazenamento;
    private final ContaService contaService;
    private final UsuarioAtual usuarioAtual;

    public DocumentoApoioService(DocumentoApoioRepository repositorio, ArmazenamentoFicheiros armazenamento,
                                 ContaService contaService, UsuarioAtual usuarioAtual) {
        this.repositorio = repositorio;
        this.armazenamento = armazenamento;
        this.contaService = contaService;
        this.usuarioAtual = usuarioAtual;
    }

    /** Coordenação: todos, incluindo os retirados. */
    @Transactional(readOnly = true)
    public List<DocumentoApoioResponse> listarTodos(Authentication autor) {
        return repositorio.findByInstituicao_IdOrderByCriadoEmDesc(instituicao(autor)).stream()
                .map(DocumentoApoioResponse::de).toList();
    }

    @Transactional
    public DocumentoApoioResponse publicar(DocumentoApoioRequest r, MultipartFile ficheiro, Authentication autor) {
        exigirDestinatario(r);
        DocumentoApoio d = new DocumentoApoio();
        d.setInstituicao(contaService.instituicaoDoAutor(autor));
        d.setPublicadoPor(usuarioAtual.usuario(autor));
        preencher(d, r);
        d.setFicheiro(armazenamento.guardarDocumento(ficheiro, PASTA, usuarioAtual.usuario(autor)));
        return DocumentoApoioResponse.de(repositorio.save(d));
    }

    @Transactional
    public DocumentoApoioResponse editar(Long id, DocumentoApoioRequest r, Authentication autor) {
        exigirDestinatario(r);
        DocumentoApoio d = daInstituicao(id, autor);
        preencher(d, r);
        return DocumentoApoioResponse.de(repositorio.save(d));
    }

    @Transactional
    public DocumentoApoioResponse substituirFicheiro(Long id, MultipartFile ficheiro, Authentication autor) {
        DocumentoApoio d = daInstituicao(id, autor);
        Ficheiro anterior = d.getFicheiro();
        d.setFicheiro(armazenamento.guardarDocumento(ficheiro, PASTA, usuarioAtual.usuario(autor)));
        DocumentoApoio guardado = repositorio.save(d);
        armazenamento.apagar(anterior);
        return DocumentoApoioResponse.de(guardado);
    }

    @Transactional
    public DocumentoApoioResponse retirar(Long id, Authentication autor) {
        return mudarAtivo(id, false, autor);
    }

    @Transactional
    public DocumentoApoioResponse repor(Long id, Authentication autor) {
        return mudarAtivo(id, true, autor);
    }

    /** Estudante, orientador ou supervisor: os ativos destinados ao seu papel. */
    @Transactional(readOnly = true)
    public List<DocumentoApoioResponse> paraMim(Authentication autor) {
        return repositorio.findByInstituicao_IdAndAtivoTrueOrderByCriadoEmDesc(instituicao(autor)).stream()
                .filter(d -> destinadoA(d, autor))
                .map(DocumentoApoioResponse::de).toList();
    }

    /** A coordenação abre qualquer um; os outros só os ativos que lhes são destinados (senão 404). */
    @Transactional(readOnly = true)
    public ResponseEntity<Resource> ficheiro(Long id, Authentication autor) {
        DocumentoApoio d = daInstituicao(id, autor);
        if (!ehCoordenacao(autor) && !(d.isAtivo() && destinadoA(d, autor))) {
            throw naoEncontrado();
        }
        return RespostaFicheiro.documento(d.getFicheiro(), armazenamento.ler(d.getFicheiro()));
    }

    private DocumentoApoioResponse mudarAtivo(Long id, boolean ativo, Authentication autor) {
        DocumentoApoio d = daInstituicao(id, autor);
        d.setAtivo(ativo);
        return DocumentoApoioResponse.de(repositorio.save(d));
    }

    private static boolean destinadoA(DocumentoApoio d, Authentication autor) {
        return (d.isParaEstudantes() && UsuarioAtual.temPapel(autor, "ESTUDANTE"))
                || (d.isParaOrientadores() && UsuarioAtual.temPapel(autor, "ORIENTADOR"))
                || (d.isParaSupervisores() && UsuarioAtual.temPapel(autor, "SUPERVISOR"));
    }

    private static boolean ehCoordenacao(Authentication autor) {
        return UsuarioAtual.temPapel(autor, "INSTITUICAO") || UsuarioAtual.temPapel(autor, "ADMIN");
    }

    private static void exigirDestinatario(DocumentoApoioRequest r) {
        if (!r.paraEstudantes() && !r.paraOrientadores() && !r.paraSupervisores()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Escolha pelo menos um destinatário.");
        }
    }

    private static void preencher(DocumentoApoio d, DocumentoApoioRequest r) {
        d.setTitulo(r.titulo().trim());
        d.setDescricao(r.descricao() == null || r.descricao().isBlank() ? null : r.descricao().trim());
        d.setParaEstudantes(r.paraEstudantes());
        d.setParaOrientadores(r.paraOrientadores());
        d.setParaSupervisores(r.paraSupervisores());
    }

    private DocumentoApoio daInstituicao(Long id, Authentication autor) {
        return repositorio.findByIdAndInstituicao_Id(id, instituicao(autor)).orElseThrow(DocumentoApoioService::naoEncontrado);
    }

    private Long instituicao(Authentication autor) {
        return contaService.instituicaoDoAutor(autor).getId();
    }

    private static RecursoNaoEncontradoException naoEncontrado() {
        return new RecursoNaoEncontradoException("Documento não encontrado.");
    }
}
