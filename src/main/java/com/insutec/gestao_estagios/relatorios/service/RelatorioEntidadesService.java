package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;

import com.insutec.gestao_estagios.relatorios.repository.RelatorioEntidadesRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Monta as Entidades Acolhedoras (consulta no {@link RelatorioEntidadesRepository}): as entidades com vagas publicadas no ano letivo (para os cursos da instituição, ou sem
 * cursos-alvo) ou com estágios do ano de estudantes da instituição.
 */
@Component
public class RelatorioEntidadesService {

    /** {@code vagas} e {@code lugares}: null nas entidades externas e na interna, que não publicam vagas. */
    public record LinhaEntidade(String entidade, String setor, Integer vagas, Integer lugares, int estagios, int emCurso,
                                int concluidos) {
    }

    private final RelatorioEntidadesRepository repositorio;

    public RelatorioEntidadesService(RelatorioEntidadesRepository repositorio) {
        this.repositorio = repositorio;
    }

    @Transactional(readOnly = true)
    public List<LinhaEntidade> recolher(Ambito a) {
        return repositorio.entidades(a).stream().map(e -> new LinhaEntidade(e.nome(), e.setor(), e.semVagas() ? null : e.vagas(),
                e.semVagas() ? null : e.lugares(), e.estagios(), e.emCurso(), e.concluidos())).toList();
    }
}
