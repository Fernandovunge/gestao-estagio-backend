package com.insutec.gestao_estagios.estudantes.service;

import com.insutec.gestao_estagios.ia.vetores.MarcadorVetores;
import com.insutec.gestao_estagios.cursos.entity.Curso;
import com.insutec.gestao_estagios.cursos.service.CursoService;
import com.insutec.gestao_estagios.estudantes.dto.AtualizarEstudanteRequest;
import com.insutec.gestao_estagios.estudantes.dto.EstudanteRegistadoResponse;
import com.insutec.gestao_estagios.estudantes.dto.EstudanteResponse;
import com.insutec.gestao_estagios.estudantes.dto.ResgistroEstudanteRequest;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Os DTOs são construídos dentro do serviço, com a transação ativa,
 * porque as relações com Usuario e Curso são LAZY.
 */
@Service
public class EstudanteService {

    private final UsuarioRepository usuarioRepository;
    private final EstudanteRepository estudanteRepository;
    private final ContaService contaService;
    private final CursoService cursoService;
    private final MarcadorVetores marcador;

    private final com.insutec.gestao_estagios.identity.service.AlteracaoEmailConsulta emailPendente;

    public EstudanteService(
            UsuarioRepository usuarioRepository,
            EstudanteRepository estudanteRepository,
            ContaService contaService,
            CursoService cursoService,
            MarcadorVetores marcador,
            com.insutec.gestao_estagios.identity.service.AlteracaoEmailConsulta emailPendente) {

        this.emailPendente = emailPendente;
        this.usuarioRepository = usuarioRepository;
        this.estudanteRepository = estudanteRepository;
        this.contaService = contaService;
        this.cursoService = cursoService;
        this.marcador = marcador;
    }

    /**
     * Regista o estudante com uma senha temporária aleatória, que tem de
     * ser trocada no primeiro acesso.
     */
    @Transactional
    public EstudanteRegistadoResponse registarEstudante(
            ResgistroEstudanteRequest request,
            Authentication autor) {

        String numeroEstudante = request.numeroEstudante().trim();

        if (estudanteRepository.existsByNumeroEstudante(numeroEstudante)) {
            throw new RecursoDuplicadoException(
                    "Já existe um estudante com este número.");
        }

        Instituicao instituicao = contaService.instituicaoDoAutor(autor);

        // Validar o curso antes de criar a conta.
        Curso curso = request.cursoId() == null
                ? null
                : cursoService.obterAtivo(request.cursoId(), instituicao.getId());

        ContaService.ContaCriada conta = contaService.criarConta(new ContaService.NovaConta(
                request.nomeCompleto(), request.email(), "ESTUDANTE", instituicao));

        Estudante estudante = new Estudante(conta.usuario(), numeroEstudante);
        estudante.setInstituicao(instituicao);
        estudante.setCurso(curso);
        estudante.setAnoCurricular(request.anoCurricular());

        Estudante guardado = estudanteRepository.save(estudante);
        marcador.estudante(conta.usuario().getId());
        EstudanteResponse dados = converterParaResponse(guardado);

        return new EstudanteRegistadoResponse(
                dados.id(), dados.nomeCompleto(), dados.email(), dados.numeroEstudante(),
                dados.contaAtiva(), dados.cursoId(), dados.cursoNome(), dados.anoCurricular(),
                conta.senhaTemporaria());
    }

    /**
     * Atualiza os dados geridos pela coordenação: nome, email, curso e ano.
     * Curso e ano omitidos (null) mantêm o valor atual.
     * Não altera o número de estudante, a senha, os papéis nem o estado da conta.
     */
    @Transactional
    public EstudanteResponse atualizarEstudante(
            Long id,
            AtualizarEstudanteRequest request) {

        Estudante estudante = estudanteRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Estudante não encontrado."
                ));

        Usuario usuario = estudante.getUsuario();
        String bi = com.insutec.gestao_estagios.shared.validacao.Bi.normalizar(request.numeroBi());
        if (bi != null && estudanteRepository.existsByNumeroBiAndIdNot(bi, estudante.getId())) {
            throw new RecursoDuplicadoException("Já existe um estudante com este n.º do BI.");
        }

        // Campos opcionais omitidos (null) mantêm o valor atual.
        if (request.cursoId() != null) {
            estudante.setCurso(cursoService.obterAtivo(
                    request.cursoId(), estudante.getInstituicao().getId()));
        }
        if (request.anoCurricular() != null) {
            estudante.setAnoCurricular(request.anoCurricular());
        }

        usuario.setNomeCompleto(request.nomeCompleto().trim());
        usuario.setTelefone(com.insutec.gestao_estagios.shared.validacao.Telefone.normalizar(request.telefone()));
        estudante.setNumeroBi(bi);
        estudante.setTurma(com.insutec.gestao_estagios.shared.validacao.Texto.opcional(request.turma()));
        estudante.setTurno(request.turno());
        estudante.setEmergenciaNome(com.insutec.gestao_estagios.shared.validacao.Texto.opcional(request.emergenciaNome()));
        estudante.setEmergenciaParentesco(com.insutec.gestao_estagios.shared.validacao.Texto.opcional(request.emergenciaParentesco()));
        estudante.setEmergenciaTelefone(com.insutec.gestao_estagios.shared.validacao.Telefone.normalizar(request.emergenciaTelefone()));
        usuarioRepository.save(usuario);
        marcador.estudante(estudante.getId());

        return converterParaResponse(estudante);
    }

    @Transactional(readOnly = true)
    public Page<EstudanteResponse> listarEstudantes(
            Pageable pageable) {

        return estudanteRepository.findAll(pageable)
                .map(this::converterParaResponse);
    }

    /**
     * Consulta um estudante pelo identificador interno.
     */
    @Transactional(readOnly = true)
    public EstudanteResponse obterPorId(Long id) {

        Estudante estudante = estudanteRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Estudante não encontrado."
                ));

        return converterParaResponse(estudante);
    }

    /**
     * Consulta um estudante pelo número de estudante.
     */
    @Transactional(readOnly = true)
    public EstudanteResponse obterPorNumero(
            String numeroEstudante) {

        Estudante estudante =
                estudanteRepository.findByNumeroEstudante(
                        numeroEstudante.trim()
                ).orElseThrow(() ->
                        new RecursoNaoEncontradoException(
                                "Estudante não encontrado."
                        )
                );

        return converterParaResponse(estudante);
    }

    @Transactional
    public EstudanteResponse ativarConta(Long id) {
        return alterarEstadoConta(id, true);
    }

    @Transactional
    public EstudanteResponse desativarConta(Long id) {
        return alterarEstadoConta(id, false);
    }

    private EstudanteResponse alterarEstadoConta(
            Long id,
            boolean ativa) {

        Estudante estudante = estudanteRepository.findById(id)
                .orElseThrow(() ->
                        new RecursoNaoEncontradoException(
                                "Estudante não encontrado."
                        )
                );

        Usuario usuario = estudante.getUsuario();
        usuario.setContaAtiva(ativa);

        usuarioRepository.save(usuario);

        return converterParaResponse(estudante);
    }

    /**
     * Pesquisa por número, nome ou e-mail.
     */
    @Transactional(readOnly = true)
    public Page<EstudanteResponse> pesquisarEstudantes(
            String termo,
            Pageable pageable) {

        if (termo == null || termo.isBlank()) {
            return listarEstudantes(pageable);
        }

        String pesquisa = termo.trim();

        return estudanteRepository
                .findByNumeroEstudanteContainingIgnoreCaseOrUsuario_NomeCompletoContainingIgnoreCase(
                        pesquisa,
                        pesquisa,
                        pageable
                )
                .map(this::converterParaResponse);
    }

    /**
     * Constrói o DTO enquanto a transação está activa.
     */
    private EstudanteResponse converterParaResponse(
            Estudante estudante) {

        Usuario usuario = estudante.getUsuario();

        Curso curso = estudante.getCurso();

        return new EstudanteResponse(
                estudante.getId(),
                usuario.getNomeCompleto(),
                usuario.getEmail(),
                estudante.getNumeroEstudante(),
                Boolean.TRUE.equals(usuario.getContaAtiva()),
                curso != null ? curso.getId() : null,
                curso != null ? curso.getNome() : null,
                estudante.getAnoCurricular(),
                usuario.getTelefone(),
                estudante.getNumeroBi(),
                estudante.getTurma(),
                estudante.getTurno() == null ? null : estudante.getTurno().name(),
                estudante.getEmergenciaNome(),
                estudante.getEmergenciaParentesco(),
                estudante.getEmergenciaTelefone(),
                emailPendente.pendente(usuario.getId()).orElse(null)
        );
    }
}

