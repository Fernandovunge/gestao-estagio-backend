package com.insutec.gestao_estagios.vagas.service;

import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.empresas.repository.EmpresaRepository;
import com.insutec.gestao_estagios.shared.exception.AcessoNegadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.vagas.dto.RegistrarVagaRequest;
import com.insutec.gestao_estagios.vagas.dto.VagaResponse;
import com.insutec.gestao_estagios.vagas.entity.EstadoVaga;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import com.insutec.gestao_estagios.vagas.repository.VagaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;

@Service
public class VagaService {

    private final VagaRepository vagaRepository;
    private final EmpresaRepository empresaRepository;

    public VagaService(
            VagaRepository vagaRepository,
            EmpresaRepository empresaRepository
    ) {
        this.vagaRepository = vagaRepository;
        this.empresaRepository = empresaRepository;
    }

    @Transactional
    public VagaResponse registarVaga(
            RegistrarVagaRequest request,
            Authentication autenticacao
    ) {
        Empresa empresa = obterEmpresaAutenticada(autenticacao);

        validarEmpresaParaPublicacao(empresa);
        validarDadosDaVaga(request);

        Vaga vaga = new Vaga();

        vaga.setEmpresa(empresa);
        vaga.setTitulo(request.titulo().trim());
        vaga.setDescricao(request.descricao().trim());
        vaga.setRequisitos(normalizarTextoOpcional(request.requisitos()));
        vaga.setAreaFormacao(request.areaFormacao().trim());
        vaga.setModalidade(normalizarModalidade(request.modalidade()));
        vaga.setLocalizacao(normalizarTextoOpcional(request.localizacao()));
        vaga.setNumeroVagas(request.numeroVagas());
        vaga.setDataLimiteCandidatura(request.dataLimiteCandidatura());
        vaga.setEstado(EstadoVaga.RASCUNHO);

        Vaga vagaGuardada = vagaRepository.save(vaga);

        return converterParaResposta(vagaGuardada);
    }

    @Transactional
    public VagaResponse publicarVaga(
            Long id,
            Authentication autenticacao
    ) {
        Empresa empresa = obterEmpresaAutenticada(autenticacao);
        validarEmpresaParaPublicacao(empresa);

        Vaga vaga = obterVaga(id);

        validarPropriedadeDaVaga(vaga, empresa);

        if (vaga.getEstado() != EstadoVaga.RASCUNHO) {
            throw new RegraNegocioException(
                    "Só é possível publicar vagas que estejam em rascunho."
            );
        }

        if (vaga.getDataLimiteCandidatura().isBefore(LocalDate.now())) {
            throw new RegraNegocioException(
                    "Não é possível publicar uma vaga cuja data-limite já passou."
            );
        }

        vaga.setEstado(EstadoVaga.PUBLICADA);
        vaga.setDataPublicacao(Instant.now());

        return converterParaResposta(vagaRepository.save(vaga));
    }

    @Transactional
    public VagaResponse encerrarVaga(
            Long id,
            Authentication autenticacao
    ) {
        Empresa empresa = obterEmpresaAutenticada(autenticacao);
        Vaga vaga = obterVaga(id);

        validarPropriedadeDaVaga(vaga, empresa);

        if (vaga.getEstado() != EstadoVaga.PUBLICADA) {
            throw new RegraNegocioException(
                    "Só é possível encerrar uma vaga publicada."
            );
        }

        vaga.setEstado(EstadoVaga.ENCERRADA);

        return converterParaResposta(vagaRepository.save(vaga));
    }

    @Transactional(readOnly = true)
    public Page<VagaResponse> listarVagasPublicadas(Pageable pageable) {
        return vagaRepository
                .findByEstadoAndEmpresa_ContaAtivaTrueAndEmpresa_EstadoAprovacao(
                        EstadoVaga.PUBLICADA,
                        EstadoAprovacaoEmpresa.APROVADA,
                        pageable
                )
                .map(this::converterParaResposta);
    }

    @Transactional(readOnly = true)
    public Page<VagaResponse> listarMinhasVagas(
            Authentication autenticacao,
            Pageable pageable
    ) {
        Empresa empresa = obterEmpresaAutenticada(autenticacao);

        return vagaRepository
                .findByEmpresa_Id(empresa.getId(), pageable)
                .map(this::converterParaResposta);
    }

    @Transactional(readOnly = true)
    public VagaResponse obterVagaPublicada(Long id) {
        Vaga vaga = obterVaga(id);

        if (vaga.getEstado() != EstadoVaga.PUBLICADA
                || !Boolean.TRUE.equals(vaga.getEmpresa().getContaAtiva())
                || vaga.getEmpresa().getEstadoAprovacao()
                != EstadoAprovacaoEmpresa.APROVADA) {
            throw new RecursoNaoEncontradoException(
                    "A vaga não está disponível para consulta pública."
            );
        }

        return converterParaResposta(vaga);
    }

    private static final Set<String> MODALIDADES =
            Set.of("PRESENCIAL", "REMOTO", "HIBRIDO");

    private Empresa obterEmpresaAutenticada(Authentication autenticacao) {
        if (autenticacao == null || !autenticacao.isAuthenticated()) {
            throw new AcessoNegadoException(
                    "É necessário iniciar sessão para executar esta operação."
            );
        }

        // O "subject" do JWT é o ID do utilizador (ver JwtService).
        Long usuarioId;
        try {
            usuarioId = Long.valueOf(autenticacao.getName().trim());
        } catch (NumberFormatException ex) {
            throw new AcessoNegadoException(
                    "Não foi possível identificar o utilizador autenticado."
            );
        }

        return empresaRepository.findByUsuarioResponsavel_Id(usuarioId)
                .orElseThrow(() -> new AcessoNegadoException(
                        "O utilizador autenticado não está associado a uma empresa."
                ));
    }

    private void validarEmpresaParaPublicacao(Empresa empresa) {
        if (!Boolean.TRUE.equals(empresa.getContaAtiva())) {
            throw new RegraNegocioException(
                    "A empresa está inativa e não pode publicar vagas."
            );
        }

        if (empresa.getEstadoAprovacao()
                != EstadoAprovacaoEmpresa.APROVADA) {
            throw new RegraNegocioException(
                    "A empresa precisa de estar aprovada para publicar vagas."
            );
        }
    }

    private void validarDadosDaVaga(RegistrarVagaRequest pedido) {
        if (!MODALIDADES.contains(normalizarModalidade(pedido.modalidade()))) {
            throw new RegraNegocioException(
                    "Modalidade inválida. Utilize PRESENCIAL, REMOTO ou HIBRIDO."
            );
        }

        if (pedido.dataLimiteCandidatura().isBefore(LocalDate.now())) {
            throw new RegraNegocioException(
                    "A data-limite de candidatura não pode estar no passado."
            );
        }
    }

    private void validarPropriedadeDaVaga(Vaga vaga, Empresa empresa) {
        if (!vaga.getEmpresa().getId().equals(empresa.getId())) {
            throw new AcessoNegadoException(
                    "Não tem autorização para gerir esta vaga."
            );
        }
    }

    private Vaga obterVaga(Long id) {
        return vagaRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Não foi encontrada uma vaga com o identificador " + id + "."
                ));
    }

    private String normalizarModalidade(String modalidade) {
        return modalidade.trim().toUpperCase(Locale.ROOT);
    }

    private String normalizarTextoOpcional(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }

        return texto.trim();
    }

    private VagaResponse converterParaResposta(Vaga vaga) {
        return new VagaResponse(
                vaga.getId(),
                vaga.getEmpresa().getId(),
                vaga.getEmpresa().getNome(),
                vaga.getTitulo(),
                vaga.getDescricao(),
                vaga.getRequisitos(),
                vaga.getAreaFormacao(),
                vaga.getModalidade(),
                vaga.getLocalizacao(),
                vaga.getNumeroVagas(),
                vaga.getDataPublicacao(),
                vaga.getDataLimiteCandidatura(),
                vaga.getEstado(),
                vaga.getCriadoEm(),
                vaga.getAtualizadoEm()
        );
    }
}