package com.insutec.gestao_estagios.estudantes.service;



import com.insutec.gestao_estagios.estudantes.dto.AtualizarEstudanteRequest;
import com.insutec.gestao_estagios.estudantes.dto.EstudanteResponse;
import com.insutec.gestao_estagios.estudantes.dto.ResgistroEstudanteRequest;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.identity.entity.Papel;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.identity.repository.PapelRepository;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.instituicao.repository.InstituicaoRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;

@Service
public class EstudanteService {

    private final UsuarioRepository usuarioRepository;
    private final EstudanteRepository estudanteRepository;
    private final InstituicaoRepository instituicaoRepository;
    private final PapelRepository papelRepository;
    private final PasswordEncoder passwordEncoder;

    public EstudanteService(
            UsuarioRepository usuarioRepository,
            EstudanteRepository estudanteRepository,
            InstituicaoRepository instituicaoRepository,
            PapelRepository papelRepository,
            PasswordEncoder passwordEncoder) {

        this.usuarioRepository = usuarioRepository;
        this.estudanteRepository = estudanteRepository;
        this.instituicaoRepository = instituicaoRepository;
        this.papelRepository = papelRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     *
     * @param request
     * @return  EstudanteResponse(
     *                 estudanteGuardado.getId(),
     *                 usuarioGuardado.getNomeCompleto(),
     *                 usuarioGuardado.getEmail(),
     *                 estudanteGuardado.getNumeroEstudante()
     *         )
     * @descricão: a relação entre Estudante e Usuario é LAZY.
     * Como o serviço termina a transação antes de o controlador
     * construir a resposta, aceder aos dados do utilizador no
     * controlador pode provocar LazyInitializationException, por isso a melhor opção
     * é construir o DTO dentro do serviço, enquanto a transação ainda está ativa
     */
    @Transactional
    public EstudanteResponse registarEstudante(ResgistroEstudanteRequest request) {

        String numeroEstudante = request.numeroEstudante().trim();
        String email = request.email().trim().toLowerCase(
                java.util.Locale.ROOT
        );
        String nomeCompleto =
                request.nomeCompleto().trim();

        if (estudanteRepository.existsByNumeroEstudante(numeroEstudante)) {
            throw new RecursoDuplicadoException(
                    "Já existe um estudante com este número."
            );
        }

        if (usuarioRepository.existsByEmail(email)) {
            throw new RecursoDuplicadoException(
                    "Já existe uma conta associada a este email."
            );
        }

        Papel papelEstudante = papelRepository.findByNome("ESTUDANTE")
                .orElseThrow(() -> new IllegalStateException(
                        "O papel ESTUDANTE não está configurado."));

        Usuario usuario = new Usuario();
        usuario.setNomeCompleto(request.nomeCompleto().trim());
        usuario.setEmail(email);
        usuario.setHashSenha(passwordEncoder.encode(request.numeroEstudante()));
        usuario.setContaAtiva(true);
        usuario.setContaNaoBloqueada(true);
        usuario.setAlteracaoSenhaObrigatoria(true);
        usuario.setPapeis(Set.of(papelEstudante));

        Usuario usuarioGuardado = usuarioRepository.save(usuario);

        Instituicao instituicao = instituicaoRepository
                .findBySiglaIgnoreCase("INSUTEC")
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "A instituição INSUTEC não está registada."
                ));
        Estudante estudante = new Estudante(
                usuarioGuardado,
                numeroEstudante
        );

        estudante.setInstituicao(instituicao);

        Estudante estudanteGuardado =
                estudanteRepository.save(estudante);
        return new EstudanteResponse(
                estudanteGuardado.getId(),
                usuarioGuardado.getNomeCompleto(),
                usuarioGuardado.getEmail(),
                estudanteGuardado.getNumeroEstudante(),
                usuarioGuardado.getContaAtiva()
        );
    }


    /**
     * Actualiza os dados pessoais de um estudante.
     * Não altera o número de estudante, a senha, os papéis
     * nem o estado da conta.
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

        String nomeCompleto = request.nomeCompleto().trim();
        String email = request.email().trim()
                .toLowerCase(Locale.ROOT);

        if (usuarioRepository.existsByEmailAndIdNot(
                email, usuario.getId())) {
            throw new RecursoDuplicadoException(
                    "Já existe uma conta associada a este e-mail."
            );
        }

        usuario.setNomeCompleto(nomeCompleto);
        usuario.setEmail(email);

        usuarioRepository.save(usuario);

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

        return new EstudanteResponse(
                estudante.getId(),
                usuario.getNomeCompleto(),
                usuario.getEmail(),
                estudante.getNumeroEstudante(),
                usuario.getContaAtiva()
        );
    }
}

