package com.insutec.gestao_estagios.vagas.service;

import com.insutec.gestao_estagios.competencias.entity.Competencia;
import com.insutec.gestao_estagios.competencias.repository.CompetenciaRepository;
import com.insutec.gestao_estagios.cursos.entity.Curso;
import com.insutec.gestao_estagios.cursos.repository.CursoRepository;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.estudantes.dto.CursoResumo;
import com.insutec.gestao_estagios.ia.vetores.MarcadorVetores;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.vagas.dto.SubstituirCursosAlvoRequest;
import com.insutec.gestao_estagios.vagas.dto.SubstituirVagaCompetenciasRequest;
import com.insutec.gestao_estagios.vagas.dto.VagaCompetenciaRequest;
import com.insutec.gestao_estagios.vagas.dto.VagaCompetenciaResponse;
import com.insutec.gestao_estagios.vagas.entity.EstadoVaga;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import com.insutec.gestao_estagios.vagas.entity.VagaCompetencia;
import com.insutec.gestao_estagios.vagas.repository.VagaRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Competências pedidas e cursos-alvo de uma vaga (usados na compatibilidade). */
@Service
public class VagaRequisitosService {

    private final VagaRepository vagaRepository;
    private final EmpresaAtual empresaAtual;
    private final CompetenciaRepository competenciaRepository;
    private final CursoRepository cursoRepository;
    private final MarcadorVetores marcador;

    public VagaRequisitosService(VagaRepository vagaRepository, EmpresaAtual empresaAtual,
                                 CompetenciaRepository competenciaRepository, CursoRepository cursoRepository,
                                 MarcadorVetores marcador) {
        this.vagaRepository = vagaRepository;
        this.empresaAtual = empresaAtual;
        this.competenciaRepository = competenciaRepository;
        this.cursoRepository = cursoRepository;
        this.marcador = marcador;
    }

    /**
     * Substitui as competências pedidas. As relações que se mantêm são atualizadas
     * no sítio, para o Hibernate não inserir a mesma chave antes de apagar.
     */
    @Transactional
    public List<VagaCompetenciaResponse> substituirCompetencias(Long vagaId, SubstituirVagaCompetenciasRequest pedido,
                                                                Authentication autor) {
        Vaga vaga = vagaAlteravel(vagaId, autor);

        Map<Long, Competencia> catalogo = competenciaRepository.findAllById(
                        pedido.competencias().stream().map(VagaCompetenciaRequest::competenciaId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Competencia::getId, Function.identity()));

        Map<Long, VagaCompetenciaRequest> pedidas = new LinkedHashMap<>();
        for (VagaCompetenciaRequest item : pedido.competencias()) {
            Competencia competencia = catalogo.get(item.competenciaId());
            if (competencia == null) {
                throw new RegraNegocioException("Competência " + item.competenciaId() + " não existe.");
            }
            if (pedidas.putIfAbsent(item.competenciaId(), item) != null) {
                throw new RegraNegocioException("Competência repetida: " + competencia.getNome() + ".");
            }
        }

        vaga.getCompetencias().removeIf(vc -> !pedidas.containsKey(vc.getCompetencia().getId()));
        for (VagaCompetencia existente : vaga.getCompetencias()) {
            VagaCompetenciaRequest item = pedidas.remove(existente.getCompetencia().getId());
            existente.setObrigatoria(item.obrigatoria());
            existente.setNivelMinimo((short) item.nivelMinimo());
        }
        pedidas.values().forEach(item -> vaga.getCompetencias().add(new VagaCompetencia(
                vaga, catalogo.get(item.competenciaId()), item.obrigatoria(), (short) item.nivelMinimo())));

        marcador.vaga(vaga.getId());
        return competencias(vaga);
    }

    @Transactional
    public List<CursoResumo> substituirCursosAlvo(Long vagaId, SubstituirCursosAlvoRequest pedido,
                                                  Authentication autor) {
        Vaga vaga = vagaAlteravel(vagaId, autor);

        Set<Long> ids = new HashSet<>(pedido.cursoIds());
        Map<Long, Curso> encontrados = cursoRepository.findAllById(ids).stream()
                .filter(c -> Boolean.TRUE.equals(c.getAtivo()))
                .collect(Collectors.toMap(Curso::getId, Function.identity()));
        for (Long id : pedido.cursoIds()) {
            if (!encontrados.containsKey(id)) {
                throw new RegraNegocioException("Curso " + id + " não existe ou está inativo.");
            }
        }

        vaga.getCursosAlvo().removeIf(c -> !ids.contains(c.getId()));
        Set<Long> atuais = vaga.getCursosAlvo().stream().map(Curso::getId).collect(Collectors.toSet());
        encontrados.values().stream().filter(c -> !atuais.contains(c.getId())).forEach(vaga.getCursosAlvo()::add);

        marcador.vaga(vaga.getId());
        return cursosAlvo(vaga);
    }

    public static List<VagaCompetenciaResponse> competencias(Vaga vaga) {
        return vaga.getCompetencias().stream()
                .map(vc -> new VagaCompetenciaResponse(vc.getCompetencia().getId(), vc.getCompetencia().getNome(),
                        vc.isObrigatoria(), vc.getNivelMinimo()))
                .sorted(Comparator.comparing(VagaCompetenciaResponse::nome))
                .toList();
    }

    public static List<CursoResumo> cursosAlvo(Vaga vaga) {
        return vaga.getCursosAlvo().stream()
                .map(c -> new CursoResumo(c.getId(), c.getNome()))
                .sorted(Comparator.comparing(CursoResumo::nome))
                .toList();
    }

    private Vaga vagaAlteravel(Long vagaId, Authentication autor) {
        Long empresaId = empresaAtual.obter(autor).getId();
        Vaga vaga = vagaRepository.findById(vagaId)
                .filter(v -> v.getEmpresa().getId().equals(empresaId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Vaga não encontrada."));
        if (vaga.getEstado() == EstadoVaga.ENCERRADA) {
            throw new RegraNegocioException("Não é possível alterar uma vaga encerrada.");
        }
        return vaga;
    }
}
