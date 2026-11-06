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
    private final EdicaoVagaService edicao;
    private final com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual usuarioAtual;
    private final org.springframework.context.ApplicationEventPublisher eventos;

    public VagaRequisitosService(VagaRepository vagaRepository, EmpresaAtual empresaAtual,
                                 CompetenciaRepository competenciaRepository, CursoRepository cursoRepository,
                                 MarcadorVetores marcador, EdicaoVagaService edicao,
                                 com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual usuarioAtual,
                                 org.springframework.context.ApplicationEventPublisher eventos) {
        this.edicao = edicao;
        this.usuarioAtual = usuarioAtual;
        this.eventos = eventos;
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
        return substituirCompetencias(vagaId, pedido, false, autor);
    }

    /**
     * Numa vaga publicada, mexer nas obrigatórias (acrescentar, tirar, nível, obrigatoriedade) é crítico:
     * com candidaturas ativas pede confirmação e avisa os candidatos. Fica no histórico.
     */
    @Transactional
    public List<VagaCompetenciaResponse> substituirCompetencias(Long vagaId, SubstituirVagaCompetenciasRequest pedido,
                                                                boolean confirmarCriticas, Authentication autor) {
        Vaga vaga = vagaAlteravel(vagaId, autor);
        boolean publicada = vaga.getEstado() == EstadoVaga.PUBLICADA;
        String antes = legivel(vaga);
        long ativos = 0;
        if (publicada && !obrigatorias(vaga).equals(obrigatorias(pedido))) {
            ativos = edicao.exigirConfirmacao(vaga.getId(), List.of("competencias"), confirmarCriticas);
        }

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
        if (publicada) {
            depois(vaga, "competencias", antes, legivel(vaga), ativos, "competências obrigatórias", autor);
        }
        return competencias(vaga);
    }

    private void depois(Vaga vaga, String campo, String antes, String depois, long ativos, String resumo, Authentication autor) {
        if (java.util.Objects.equals(antes, depois)) {
            return;
        }
        Long autorId = usuarioAtual.id(autor);
        edicao.registarAlteracoes(vaga, autorId, List.of(new Mudanca(campo, antes, depois)));
        if (ativos > 0) {
            eventos.publishEvent(new com.insutec.gestao_estagios.vagas.eventos.VagaAlterada(vaga.getId(), List.of(resumo), autorId));
        }
    }

    /** "Docker (2), Java (obrigatória, 3)", pelo nome; null sem competências. */
    private static String legivel(Vaga vaga) {
        String t = vaga.getCompetencias().stream()
                .sorted(Comparator.comparing(vc -> vc.getCompetencia().getNome()))
                .map(vc -> vc.getCompetencia().getNome() + (vc.isObrigatoria() ? " (obrigatória, " : " (") + vc.getNivelMinimo() + ")")
                .collect(Collectors.joining(", "));
        return t.isEmpty() ? null : t;
    }

    private static Set<String> obrigatorias(Vaga vaga) {
        return vaga.getCompetencias().stream().filter(VagaCompetencia::isObrigatoria)
                .map(vc -> vc.getCompetencia().getId() + ":" + vc.getNivelMinimo()).collect(Collectors.toSet());
    }

    private static Set<String> obrigatorias(SubstituirVagaCompetenciasRequest pedido) {
        return pedido.competencias().stream().filter(VagaCompetenciaRequest::obrigatoria)
                .map(i -> i.competenciaId() + ":" + i.nivelMinimo()).collect(Collectors.toSet());
    }

    @Transactional
    public List<CursoResumo> substituirCursosAlvo(Long vagaId, SubstituirCursosAlvoRequest pedido,
                                                  Authentication autor) {
        return substituirCursosAlvo(vagaId, pedido, false, autor);
    }

    /** Numa vaga publicada, mudar os cursos-alvo é crítico (como as competências obrigatórias). */
    @Transactional
    public List<CursoResumo> substituirCursosAlvo(Long vagaId, SubstituirCursosAlvoRequest pedido,
                                                  boolean confirmarCriticas, Authentication autor) {
        Vaga vaga = vagaAlteravel(vagaId, autor);
        boolean publicada = vaga.getEstado() == EstadoVaga.PUBLICADA;
        String antes = nomesCursos(vaga);

        Set<Long> ids = new HashSet<>(pedido.cursoIds());
        Map<Long, Curso> encontrados = cursoRepository.findAllById(ids).stream()
                .filter(c -> Boolean.TRUE.equals(c.getAtivo()))
                .collect(Collectors.toMap(Curso::getId, Function.identity()));
        for (Long id : pedido.cursoIds()) {
            if (!encontrados.containsKey(id)) {
                throw new RegraNegocioException("Curso " + id + " não existe ou está inativo.");
            }
        }

        long ativos = 0;
        boolean mudam = !vaga.getCursosAlvo().stream().map(Curso::getId).collect(Collectors.toSet()).equals(ids);
        if (publicada && mudam) {
            ativos = edicao.exigirConfirmacao(vaga.getId(), List.of("cursosAlvo"), confirmarCriticas);
        }
        vaga.getCursosAlvo().removeIf(c -> !ids.contains(c.getId()));
        Set<Long> atuais = vaga.getCursosAlvo().stream().map(Curso::getId).collect(Collectors.toSet());
        encontrados.values().stream().filter(c -> !atuais.contains(c.getId())).forEach(vaga.getCursosAlvo()::add);

        marcador.vaga(vaga.getId());
        if (publicada) {
            depois(vaga, "cursosAlvo", antes, nomesCursos(vaga), ativos, "cursos-alvo", autor);
        }
        return cursosAlvo(vaga);
    }

    /** "Informática, Redes", pelo nome; null sem cursos. */
    private static String nomesCursos(Vaga vaga) {
        String t = vaga.getCursosAlvo().stream().map(Curso::getNome).sorted().collect(Collectors.joining(", "));
        return t.isEmpty() ? null : t;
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
