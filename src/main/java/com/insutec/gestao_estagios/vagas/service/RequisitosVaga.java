package com.insutec.gestao_estagios.vagas.service;

import com.insutec.gestao_estagios.competencias.entity.Competencia;
import com.insutec.gestao_estagios.competencias.repository.CompetenciaRepository;
import com.insutec.gestao_estagios.cursos.entity.Curso;
import com.insutec.gestao_estagios.cursos.repository.CursoRepository;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.vagas.dto.VagaCompetenciaRequest;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import com.insutec.gestao_estagios.vagas.entity.VagaCompetencia;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** As regras das competências pedidas e dos cursos-alvo de uma vaga: validar, comparar e aplicar. */
@Component
public class RequisitosVaga {

    private final CompetenciaRepository competencias;
    private final CursoRepository cursos;

    public RequisitosVaga(CompetenciaRepository competencias, CursoRepository cursos) {
        this.competencias = competencias;
        this.cursos = cursos;
    }

    /** As competências pedidas, do catálogo; 422 se alguma não existe ou se repete. */
    public Map<Long, Competencia> validarCompetencias(List<VagaCompetenciaRequest> pedidas) {
        Map<Long, Competencia> catalogo = competencias.findAllById(
                        pedidas.stream().map(VagaCompetenciaRequest::competenciaId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Competencia::getId, Function.identity()));
        Set<Long> vistas = new HashSet<>();
        for (VagaCompetenciaRequest item : pedidas) {
            Competencia c = catalogo.get(item.competenciaId());
            if (c == null) {
                throw new RegraNegocioException("Competência " + item.competenciaId() + " não existe.");
            }
            if (!vistas.add(item.competenciaId())) {
                throw new RegraNegocioException("Competência repetida: " + c.getNome() + ".");
            }
        }
        return catalogo;
    }

    /** As relações que se mantêm são atualizadas no sítio, para o Hibernate não inserir a mesma chave antes de apagar. */
    public void aplicarCompetencias(Vaga vaga, List<VagaCompetenciaRequest> lista, Map<Long, Competencia> catalogo) {
        Map<Long, VagaCompetenciaRequest> pedidas = new LinkedHashMap<>();
        lista.forEach(i -> pedidas.put(i.competenciaId(), i));
        vaga.getCompetencias().removeIf(vc -> !pedidas.containsKey(vc.getCompetencia().getId()));
        for (VagaCompetencia existente : vaga.getCompetencias()) {
            VagaCompetenciaRequest item = pedidas.remove(existente.getCompetencia().getId());
            existente.setObrigatoria(item.obrigatoria());
            existente.setNivelMinimo((short) item.nivelMinimo());
        }
        pedidas.values().forEach(item -> vaga.getCompetencias().add(new VagaCompetencia(
                vaga, catalogo.get(item.competenciaId()), item.obrigatoria(), (short) item.nivelMinimo())));
    }

    /** Mudam as obrigatórias (acrescentar, tirar, nível, obrigatoriedade)? Isso é crítico numa vaga publicada. */
    public static boolean obrigatoriasMudam(Vaga vaga, List<VagaCompetenciaRequest> pedidas) {
        Set<String> antes = vaga.getCompetencias().stream().filter(VagaCompetencia::isObrigatoria)
                .map(vc -> vc.getCompetencia().getId() + ":" + vc.getNivelMinimo()).collect(Collectors.toSet());
        Set<String> depois = pedidas.stream().filter(VagaCompetenciaRequest::obrigatoria)
                .map(i -> i.competenciaId() + ":" + i.nivelMinimo()).collect(Collectors.toSet());
        return !antes.equals(depois);
    }

    /** "Docker (2), Java (obrigatória, 3)", pelo nome; null sem competências. */
    public static String competenciasLegiveis(Vaga vaga) {
        String t = vaga.getCompetencias().stream()
                .sorted(Comparator.comparing(vc -> vc.getCompetencia().getNome()))
                .map(vc -> vc.getCompetencia().getNome() + (vc.isObrigatoria() ? " (obrigatória, " : " (") + vc.getNivelMinimo() + ")")
                .collect(Collectors.joining(", "));
        return t.isEmpty() ? null : t;
    }

    /** Os cursos pedidos, ativos; 422 se algum não existe ou está inativo. */
    public Map<Long, Curso> validarCursos(Collection<Long> ids) {
        Map<Long, Curso> encontrados = cursos.findAllById(new HashSet<>(ids)).stream()
                .filter(c -> Boolean.TRUE.equals(c.getAtivo()))
                .collect(Collectors.toMap(Curso::getId, Function.identity()));
        for (Long id : ids) {
            if (!encontrados.containsKey(id)) {
                throw new RegraNegocioException("Curso " + id + " não existe ou está inativo.");
            }
        }
        return encontrados;
    }

    public void aplicarCursos(Vaga vaga, Map<Long, Curso> encontrados) {
        Set<Long> ids = encontrados.keySet();
        vaga.getCursosAlvo().removeIf(c -> !ids.contains(c.getId()));
        Set<Long> atuais = vaga.getCursosAlvo().stream().map(Curso::getId).collect(Collectors.toSet());
        encontrados.values().stream().filter(c -> !atuais.contains(c.getId())).forEach(vaga.getCursosAlvo()::add);
    }

    public static boolean cursosMudam(Vaga vaga, Collection<Long> ids) {
        return !vaga.getCursosAlvo().stream().map(Curso::getId).collect(Collectors.toSet()).equals(new HashSet<>(ids));
    }

    /** "Informática, Redes", pelo nome; null sem cursos. */
    public static String nomesCursos(Vaga vaga) {
        String t = vaga.getCursosAlvo().stream().map(Curso::getNome).sorted().collect(Collectors.joining(", "));
        return t.isEmpty() ? null : t;
    }
}
