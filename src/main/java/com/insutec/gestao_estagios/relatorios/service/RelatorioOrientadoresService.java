package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.documento.Formatos;
import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioGeralRepository;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioGeralRepository.PorClassificar;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioOrientadoresRepository;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioOrientadoresRepository.Classificacao;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioOrientadoresRepository.EstagioOrientado;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioOrientadoresRepository.Orientador;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Monta o Relatório de Professores-Orientadores (spec 2026-12-04, secção 4.2, O) de um mês: carga e acompanhamento por
 * orientador, pendências e distribuição por curso. Consultas no {@link RelatorioOrientadoresRepository} (e os relatórios
 * por classificar no {@link RelatorioGeralRepository}).
 */
@Component
public class RelatorioOrientadoresService {

    public static final String RELATORIO = "Relatório final por classificar";
    public static final String HORARIO = "Horário de estágio externo por confirmar";

    /** {@code atrasado}: algum relatório por classificar há mais de 7 dias; {@code tempoMedio}: dias (1 casa) no período, nulo sem nenhuma. */
    public record Carga(String orientador, String departamento, int emCurso, int emPreparacao, int concluidos, int porClassificar,
                        boolean atrasado, BigDecimal tempoMedio) {
    }

    public record PendenciaOrientador(String orientador, String pendencia, String estudante, long dias, boolean alerta) {
    }

    public record CursoOrientadores(String curso, int orientadores, int acompanhados, int semOrientador) {

        /** Acompanhados ÷ orientadores, 1 casa; nulo sem orientadores. */
        public BigDecimal porOrientador() {
            return orientadores == 0 ? null : BigDecimal.valueOf(acompanhados).divide(BigDecimal.valueOf(orientadores), 1, RoundingMode.HALF_UP);
        }
    }

    /** {@code acompanhados}: estágios em preparação ou em curso com orientador; {@code totalOrientadores}: distintos com eles. */
    public record Orientadores(int ativos, int acompanhados, int totalOrientadores, int semOrientador, int porClassificar,
                               int porClassificarAtrasados, BigDecimal tempoMedio, List<Carga> carga, List<PendenciaOrientador> pendencias,
                               List<CursoOrientadores> porCurso) {
    }

    private final RelatorioOrientadoresRepository repositorio;
    private final RelatorioGeralRepository geral;

    public RelatorioOrientadoresService(RelatorioOrientadoresRepository repositorio, RelatorioGeralRepository geral) {
        this.repositorio = repositorio;
        this.geral = geral;
    }

    private static boolean ativo(EstagioOrientado s) {
        return "EM_PREPARACAO".equals(s.estado()) || "EM_CURSO".equals(s.estado());
    }

    @Transactional(readOnly = true)
    public Orientadores recolher(Ambito a) {
        LocalDate hoje = Formatos.dia(a.emitidoEm());
        List<Orientador> lista = repositorio.orientadores(a);
        List<EstagioOrientado> estagios = repositorio.estagios(a);
        List<PorClassificar> porClassificar = geral.relatoriosPorClassificar(a);
        List<Classificacao> classificacoes = repositorio.classificacoes(a, a.dePeriodo(), a.atePeriodo());

        Map<Long, List<EstagioOrientado>> porOrientador = estagios.stream().filter(s -> s.orientadorId() != null)
                .collect(Collectors.groupingBy(EstagioOrientado::orientadorId));
        List<Carga> carga = new ArrayList<>();
        for (Orientador o : lista) {
            List<EstagioOrientado> seus = porOrientador.getOrDefault(o.id(), List.of());
            List<PorClassificar> relatorios = porClassificar.stream().filter(r -> Long.valueOf(o.id()).equals(r.orientadorId())).toList();
            carga.add(new Carga(o.nome(), o.departamento(), contar(seus, "EM_CURSO"), contar(seus, "EM_PREPARACAO"), contar(seus, "CONCLUIDO"),
                    relatorios.size(), relatorios.stream().anyMatch(r -> dias(r.entregue(), hoje) > RelatorioGeralService.DIAS_RELATORIO),
                    media(classificacoes.stream().filter(c -> c.orientadorId() == o.id()).toList())));
        }
        carga.sort(Comparator.comparingInt(Carga::emCurso).reversed().thenComparing(Carga::orientador));

        List<PendenciaOrientador> pendencias = new ArrayList<>();
        porClassificar.stream().filter(r -> r.orientadorId() != null).forEach(r -> pendencias.add(pendencia(r.orientador(), RELATORIO,
                r.estudante(), dias(r.entregue(), hoje))));
        repositorio.horariosPorConfirmar(a).forEach(h -> pendencias.add(pendencia(h.orientador(), HORARIO, h.estudante(),
                dias(h.confirmado(), hoje))));
        pendencias.sort(Comparator.comparingLong(PendenciaOrientador::dias).reversed().thenComparing(PendenciaOrientador::orientador));

        Map<String, List<EstagioOrientado>> porCurso = new TreeMap<>(RelatorioGeralService::compararCursos);
        estagios.stream().filter(RelatorioOrientadoresService::ativo)
                .forEach(s -> porCurso.computeIfAbsent(s.curso() == null ? RelatorioPautaService.SEM_CURSO : s.curso(), k -> new ArrayList<>()).add(s));
        List<CursoOrientadores> cursos = porCurso.entrySet().stream().map(e -> curso(e.getKey(), e.getValue())).toList();
        List<EstagioOrientado> ativos = estagios.stream().filter(RelatorioOrientadoresService::ativo).toList();
        Set<Long> distintos = new HashSet<>();
        ativos.stream().map(EstagioOrientado::orientadorId).filter(java.util.Objects::nonNull).forEach(distintos::add);

        return new Orientadores((int) lista.stream().filter(Orientador::ativo).count(),
                (int) ativos.stream().filter(s -> s.orientadorId() != null).count(), distintos.size(),
                (int) ativos.stream().filter(s -> s.orientadorId() == null).count(),
                porClassificar.size(), (int) porClassificar.stream().filter(r -> dias(r.entregue(), hoje) > RelatorioGeralService.DIAS_RELATORIO).count(),
                media(classificacoes), carga, pendencias, cursos);
    }

    private static CursoOrientadores curso(String nome, List<EstagioOrientado> ativos) {
        return new CursoOrientadores(nome, (int) ativos.stream().map(EstagioOrientado::orientadorId).filter(java.util.Objects::nonNull).distinct().count(),
                (int) ativos.stream().filter(s -> s.orientadorId() != null).count(), (int) ativos.stream().filter(s -> s.orientadorId() == null).count());
    }

    private static PendenciaOrientador pendencia(String orientador, String texto, String estudante, long dias) {
        return new PendenciaOrientador(orientador, texto, estudante, dias, dias > RelatorioGeralService.DIAS_RELATORIO);
    }

    private static int contar(List<EstagioOrientado> estagios, String estado) {
        return (int) estagios.stream().filter(s -> estado.equals(s.estado())).count();
    }

    private static long dias(java.time.Instant desde, LocalDate hoje) {
        return ChronoUnit.DAYS.between(Formatos.dia(desde), hoje);
    }

    /** A média, em dias com 1 casa, de entregue → fechada; nula sem classificações. */
    static BigDecimal media(List<Classificacao> classificacoes) {
        if (classificacoes.isEmpty()) {
            return null;
        }
        double segundos = classificacoes.stream().mapToLong(c -> Duration.between(c.entregue(), c.fechada()).getSeconds()).average().orElse(0);
        return BigDecimal.valueOf(segundos / 86400.0).setScale(1, RoundingMode.HALF_UP);
    }
}
