package com.insutec.gestao_estagios.documentos.service;

import com.insutec.gestao_estagios.documentos.dto.TipoDocumentoRequest;
import com.insutec.gestao_estagios.documentos.dto.TipoDocumentoResponse;
import com.insutec.gestao_estagios.documentos.entity.OrigemDocumento;
import com.insutec.gestao_estagios.documentos.entity.TipoDocumento;
import com.insutec.gestao_estagios.documentos.eventos.DocumentoObrigatorioPedido;
import com.insutec.gestao_estagios.documentos.repository.TipoDocumentoRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class TipoDocumentoService {

    private final TipoDocumentoRepository tipoRepository;
    private final ContaService contaService;
    private final ApplicationEventPublisher eventos;

    public TipoDocumentoService(TipoDocumentoRepository tipoRepository, ContaService contaService,
                                ApplicationEventPublisher eventos) {
        this.tipoRepository = tipoRepository;
        this.contaService = contaService;
        this.eventos = eventos;
    }

    @Transactional
    public TipoDocumentoResponse criar(TipoDocumentoRequest request, Authentication autor) {
        Instituicao instituicao = contaService.instituicaoDoAutor(autor);
        String nome = request.nome().trim();

        if (tipoRepository.existsByInstituicao_IdAndNomeIgnoreCase(instituicao.getId(), nome)) {
            throw new RecursoDuplicadoException("Já existe um tipo de documento com este nome.");
        }

        TipoDocumento tipo = new TipoDocumento();
        tipo.setInstituicao(instituicao);
        preencher(tipo, request);
        TipoDocumento guardado = tipoRepository.save(tipo);
        avisarSePassouAPedido(false, guardado, autor);
        return TipoDocumentoResponse.de(guardado);
    }

    @Transactional
    public TipoDocumentoResponse atualizar(Long id, TipoDocumentoRequest request, Authentication autor) {
        TipoDocumento tipo = obterDaInstituicao(id, autor);

        if (tipoRepository.existsByInstituicao_IdAndNomeIgnoreCaseAndIdNot(
                tipo.getInstituicao().getId(), request.nome().trim(), id)) {
            throw new RecursoDuplicadoException("Já existe um tipo de documento com este nome.");
        }

        boolean jaPedido = pedido(tipo);
        int alcanceAntes = tipo.getAplicaA().alcance();
        preencher(tipo, request);
        TipoDocumento guardado = tipoRepository.save(tipo);
        // Alargar a quem se aplica (ex.: "só sem estágio" → "todos") avisa os que passam a estar abrangidos.
        avisarSePassouAPedido(jaPedido && guardado.getAplicaA().alcance() <= alcanceAntes, guardado, autor);
        return TipoDocumentoResponse.de(guardado);
    }

    @Transactional
    public TipoDocumentoResponse definirAtivo(Long id, boolean ativo, Authentication autor) {
        TipoDocumento tipo = obterDaInstituicao(id, autor);
        boolean jaPedido = pedido(tipo);
        tipo.setAtivo(ativo);
        TipoDocumento guardado = tipoRepository.save(tipo);
        avisarSePassouAPedido(jaPedido, guardado, autor);
        return TipoDocumentoResponse.de(guardado);
    }

    /** Pedido a todos os estudantes: obrigatório e ativo. */
    private static boolean pedido(TipoDocumento tipo) {
        return Boolean.TRUE.equals(tipo.getObrigatorio()) && Boolean.TRUE.equals(tipo.getAtivo());
    }

    /** Só quando o tipo passa a ser pedido (não ao editar o nome de um que já era): os estudantes recebem um aviso. */
    private void avisarSePassouAPedido(boolean antes, TipoDocumento tipo, Authentication autor) {
        if (!antes && pedido(tipo)) {
            eventos.publishEvent(new DocumentoObrigatorioPedido(tipo.getId(), Long.valueOf(autor.getName())));
        }
    }

    /** O estudante só vê os tipos ativos; a coordenação vê todos. */
    @Transactional(readOnly = true)
    public List<TipoDocumentoResponse> listar(Authentication autor) {
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        List<TipoDocumento> tipos = UsuarioAtual.temPapel(autor, "ESTUDANTE")
                ? tipoRepository.findByInstituicao_IdAndAtivoTrueOrderByNome(instituicaoId)
                : tipoRepository.findByInstituicao_IdOrderByNome(instituicaoId);
        return tipos.stream().map(TipoDocumentoResponse::de).toList();
    }

    private TipoDocumento obterDaInstituicao(Long id, Authentication autor) {
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        return tipoRepository.findByIdAndInstituicao_Id(id, instituicaoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Tipo de documento não encontrado."));
    }

    private static void preencher(TipoDocumento tipo, TipoDocumentoRequest request) {
        tipo.setNome(request.nome().trim());
        tipo.setDescricao(request.descricao() == null || request.descricao().isBlank()
                ? null : request.descricao().trim());
        tipo.setObrigatorio(request.obrigatorio());
        if (request.visivelParaEmpresa() != null) {
            tipo.setVisivelParaEmpresa(request.visivelParaEmpresa());
        }
        if (request.origem() != null) {
            tipo.setOrigem(request.origem());
        }
        if (request.aplicaA() != null) {
            tipo.setAplicaA(request.aplicaA());
        }
        if (request.exigeValidacao() != null) {
            tipo.setExigeValidacao(request.exigeValidacao());
        }
        // Uma declaração do INSUTEC não passa pela fila de validação: o estudante envia-a e fica entregue.
        if (tipo.getOrigem() == OrigemDocumento.INSTITUICAO) {
            tipo.setExigeValidacao(false);
        }
    }
}
