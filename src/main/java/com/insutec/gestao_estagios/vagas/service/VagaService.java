package com.insutec.gestao_estagios.vagas.service;

import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.candidaturas.service.EncerramentoCandidaturas;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.ia.vetores.MarcadorVetores;
import com.insutec.gestao_estagios.shared.exception.AcessoNegadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.vagas.dto.RegistrarVagaRequest;
import com.insutec.gestao_estagios.vagas.dto.ResumoCandidaturas;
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
    private final EmpresaAtual empresaAtual;
    private final EncerramentoCandidaturas encerramento;
    private final MarcadorVetores marcador;
    private final com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository candidaturas;

    public VagaService(
            VagaRepository vagaRepository,
            EmpresaAtual empresaAtual,
            EncerramentoCandidaturas encerramento,
            MarcadorVetores marcador,
            com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository candidaturas
    ) {
        this.candidaturas = candidaturas;
        this.vagaRepository = vagaRepository;
        this.empresaAtual = empresaAtual;
        this.encerramento = encerramento;
        this.marcador = marcador;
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
        vaga.setSoCursosIndicados(Boolean.TRUE.equals(request.soCursosIndicados()));
        vaga.setAnoMinimo(request.anoMinimo());
        vaga.setModalidadeExigida(Boolean.TRUE.equals(request.modalidadeExigida()));
        vaga.setEstado(EstadoVaga.RASCUNHO);

        Vaga vagaGuardada = vagaRepository.save(vaga);
        marcador.vaga(vagaGuardada.getId());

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
        encerramento.encerrarAtivasDaVaga(vaga.getId(),
                "Encerrada automaticamente: a vaga foi encerrada pela empresa.");

        return converterParaResposta(vagaRepository.save(vaga));
    }

    @Transactional(readOnly = true)
    public Page<VagaResponse> listarVagasPublicadas(Pageable pageable) {
        // Só as abertas a candidaturas: também dentro do prazo e com um lugar livre (uma oferta por responder ocupa-o).
        return vagaRepository
                .abertasACandidaturas(RegrasVaga.hoje(),
                        com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura.OCUPAM_LUGAR, pageable)
                .map(this::paraRespostaPublica);
    }

    @Transactional(readOnly = true)
    public Page<VagaResponse> listarMinhasVagas(
            Authentication autenticacao,
            EstadoVaga estado,
            Pageable pageable
    ) {
        Empresa empresa = obterEmpresaAutenticada(autenticacao);
        Page<Vaga> pagina = estado == null
                ? vagaRepository.findByEmpresa_IdOrderByCriadoEmDesc(empresa.getId(), pageable)
                : vagaRepository.findByEmpresa_IdAndEstadoOrderByCriadoEmDesc(empresa.getId(), estado, pageable);
        java.util.Map<Long, ResumoCandidaturas> resumos = resumos(pagina.getContent().stream().map(Vaga::getId).toList());
        return pagina.map(v -> paraResposta(v, resumos.getOrDefault(v.getId(), ResumoCandidaturas.VAZIO)));
    }

    /** O funil de cada vaga, com uma consulta agrupada para toda a página. */
    private java.util.Map<Long, ResumoCandidaturas> resumos(java.util.List<Long> ids) {
        if (ids.isEmpty()) {
            return java.util.Map.of();
        }
        java.util.Map<Long, long[]> contas = new java.util.HashMap<>();
        for (Object[] linha : candidaturas.contarPorVagaEEstado(ids)) {
            long[] c = contas.computeIfAbsent((Long) linha[0], k -> new long[4]);
            long n = ((Number) linha[2]).longValue();
            switch ((com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura) linha[1]) {
                case SUBMETIDA -> c[0] += n;
                case EM_ENTREVISTA -> c[1] += n;
                case APROVADA -> c[2] += n;
                case CONFIRMADA -> c[3] += n;
                default -> { }
            }
        }
        java.util.Map<Long, ResumoCandidaturas> r = new java.util.HashMap<>();
        contas.forEach((id, c) -> r.put(id, new ResumoCandidaturas(c[0], c[1], c[2], c[3])));
        return r;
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

        return paraRespostaPublica(vaga);
    }

    private static final Set<String> MODALIDADES =
            Set.of("PRESENCIAL", "REMOTO", "HIBRIDO");

    private Empresa obterEmpresaAutenticada(Authentication autenticacao) {
        return empresaAtual.obter(autenticacao);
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
        return paraResposta(vaga);
    }

    /**
     * A vaga como a vê quem não é a empresa (estudantes, coordenação): sem o Plano Base, que é interno até o estágio
     * estar formalizado (spec 2026-11-20). Tem de correr com a transação aberta.
     */
    public VagaResponse paraRespostaPublica(Vaga vaga) {
        return paraResposta(vaga, null, false);
    }

    /** Tem de correr com a transação aberta (relações LAZY). */
    public VagaResponse paraResposta(Vaga vaga) {
        return paraResposta(vaga, null);
    }

    private VagaResponse paraResposta(Vaga vaga, ResumoCandidaturas resumo) {
        return paraResposta(vaga, resumo, true);
    }

    private VagaResponse paraResposta(Vaga vaga, ResumoCandidaturas resumo, boolean comPlanoBase) {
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
                vaga.getAtualizadoEm(),
                VagaRequisitosService.competencias(vaga),
                VagaRequisitosService.cursosAlvo(vaga),
                resumo,
                comPlanoBase ? PlanoBaseVaga.resumoDe(vaga.getPlanoModelo()) : null,
                vaga.getEmpresa().getWebsite(),
                vaga.isSoCursosIndicados(),
                vaga.getAnoMinimo(),
                vaga.isModalidadeExigida()
        );
    }
}