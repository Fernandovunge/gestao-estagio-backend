package com.insutec.gestao_estagios.cursos.service;

import com.insutec.gestao_estagios.cursos.dto.PlanoCursoRequest;
import com.insutec.gestao_estagios.cursos.dto.PlanoCursoResponse;
import com.insutec.gestao_estagios.cursos.entity.Curso;
import com.insutec.gestao_estagios.cursos.entity.PlanoCurso;
import com.insutec.gestao_estagios.cursos.entity.PlanoCursoAtividade;
import com.insutec.gestao_estagios.cursos.entity.PlanoCursoModulo;
import com.insutec.gestao_estagios.cursos.repository.CursoRepository;
import com.insutec.gestao_estagios.cursos.repository.PlanoCursoRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** O plano de estágio de cada curso (spec 2026-11-23, secção 1): só a coordenação da instituição do curso. */
@Service
public class PlanoCursoService {

    private final PlanoCursoRepository planos;
    private final CursoRepository cursos;
    private final ContaService contaService;
    private final Clock relogio;

    public PlanoCursoService(PlanoCursoRepository planos, CursoRepository cursos, ContaService contaService, Clock relogio) {
        this.planos = planos;
        this.cursos = cursos;
        this.contaService = contaService;
        this.relogio = relogio;
    }

    @Transactional(readOnly = true)
    public PlanoCursoResponse obter(Long cursoId, Authentication autor) {
        Curso curso = daInstituicao(cursoId, autor);
        return planos.findByCurso_Id(curso.getId()).map(PlanoCursoResponse::de)
                .orElseThrow(() -> new RecursoNaoEncontradoException("O curso ainda não tem plano."));
    }

    @Transactional
    public PlanoCursoResponse gravar(Long cursoId, PlanoCursoRequest r, Authentication autor) {
        Curso curso = daInstituicao(cursoId, autor);
        if (r.modulos() == null || r.modulos().isEmpty()) {
            throw new RegraNegocioException("O plano tem de ter pelo menos um módulo.");
        }
        Instant agora = Instant.now(relogio);
        PlanoCurso p = planos.findByCurso_Id(curso.getId()).orElseGet(() -> {
            PlanoCurso novo = new PlanoCurso();
            novo.setCurso(curso);
            novo.setCriadoEm(agora);
            return novo;
        });
        p.setAtualizadoEm(agora);
        p.getModulos().clear();
        int ordem = 1;
        for (PlanoCursoRequest.Modulo m : r.modulos()) {
            PlanoCursoModulo modulo = new PlanoCursoModulo();
            modulo.setPlano(p);
            modulo.setOrdem(ordem++);
            modulo.setNome(m.nome().trim());
            modulo.setObjetivo(vazioParaNull(m.objetivo()));
            modulo.setHoras(m.horas());
            int ordemAtividade = 1;
            for (PlanoCursoRequest.AtividadeItem a : m.atividades() == null ? List.<PlanoCursoRequest.AtividadeItem>of() : m.atividades()) {
                PlanoCursoAtividade atividade = new PlanoCursoAtividade();
                atividade.setModulo(modulo);
                atividade.setOrdem(ordemAtividade++);
                atividade.setTitulo(a.titulo().trim());
                atividade.setDescricao(vazioParaNull(a.descricao()));
                modulo.getAtividades().add(atividade);
            }
            p.getModulos().add(modulo);
        }
        return PlanoCursoResponse.de(planos.save(p));
    }

    /** Para criar um estágio interno: o plano do curso, se houver. */
    @Transactional(readOnly = true)
    public Optional<PlanoCurso> planoDoCurso(Long cursoId) {
        return planos.findByCurso_Id(cursoId);
    }

    private Curso daInstituicao(Long cursoId, Authentication autor) {
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        return cursos.findById(cursoId)
                .filter(c -> c.getInstituicao().getId().equals(instituicaoId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Curso não encontrado."));
    }

    private static String vazioParaNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
