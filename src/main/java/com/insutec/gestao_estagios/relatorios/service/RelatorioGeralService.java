package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.estagios.dto.AcompanhamentoResponse;
import com.insutec.gestao_estagios.estagios.service.AcompanhamentoService;
import com.insutec.gestao_estagios.relatorios.documento.Formatos;
import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioGeralRepository;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioGeralRepository.EmCurso;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioGeralRepository.PorClassificar;
import com.insutec.gestao_estagios.relatorios.service.RelatorioMapaService.LinhaMapa;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Monta o Relatório Geral de Acompanhamento (spec 2026-12-04, secção 4.2, G) de um mês: síntese, assuntos pendentes da
 * coordenação, situação por curso (do mapa), movimento (mês, mês anterior, acumulado do ano) e as entidades com mais
 * estágios em curso. Consultas no {@link RelatorioGeralRepository}.
 */
@Component
public class RelatorioGeralService {

    /** Dias a partir dos quais uma pendência é de prioridade Alta (relatórios finais: {@link #DIAS_RELATORIO}). */
    static final int DIAS_ALTA = 3;
    public static final int DIAS_RELATORIO = 7;
    static final int ENTIDADES = 5;

    public static final String DOCUMENTOS = "Documentos de estudantes por validar";
    public static final String SEM_ORIENTADOR = "Estágios sem orientador";
    public static final String RELATORIOS = "Relatórios finais por classificar";
    public static final String INTERRUPCOES = "Pedidos de interrupção por decidir";
    public static final String EXTERNOS = "Pedidos de estágio externo por analisar";

    /** {@code dias}: a antiguidade do caso mais antigo. */
    public record Pendencia(String assunto, int casos, String referencia, long dias, boolean alta) {
    }

    public record CursoSituacao(String curso, int emPreparacao, int emCurso, int concluidos, int desistentes, int semEstagio) {
    }

    /** {@code anterior}: nulo quando o mês é o primeiro do ano letivo. */
    public record Movimento(String indicador, int mes, Integer anterior, int acumulado) {
    }

    /** {@code assiduidade}: a média dos estágios em curso com acompanhamento, em % inteiros; nula sem nenhum. */
    public record EntidadeTop(String entidade, int emCurso, int vagasAbertas, Integer assiduidade, int registosPorValidar) {
    }

    /** {@code mes} e {@code mesAnterior}: os nomes ("Novembro"); {@code mesAnterior} nulo no primeiro mês do ano. */
    public record Geral(int emCurso, int entidadesEmCurso, int iniciados, int concluidos, int interrompidos, int semEstagio,
                        List<Pendencia> pendencias, List<CursoSituacao> porCurso, String mes, String mesAnterior,
                        List<Movimento> movimento, List<EntidadeTop> entidades) {

        public int casosPendentes() {
            return pendencias.stream().mapToInt(Pendencia::casos).sum();
        }
    }

    private final RelatorioGeralRepository repositorio;
    private final RelatorioMapaService mapa;
    private final AcompanhamentoService acompanhamento;

    public RelatorioGeralService(RelatorioGeralRepository repositorio, RelatorioMapaService mapa, AcompanhamentoService acompanhamento) {
        this.repositorio = repositorio;
        this.mapa = mapa;
        this.acompanhamento = acompanhamento;
    }

    @Transactional(readOnly = true)
    public Geral recolher(Ambito a) {
        LocalDate hoje = Formatos.dia(a.emitidoEm());
        List<LinhaMapa> alunos = mapa.recolher(a);
        List<CursoSituacao> porCurso = porCurso(alunos);
        int semEstagio = porCurso.stream().mapToInt(CursoSituacao::semEstagio).sum();

        Ambito anterior = a.mesAnterior();
        Timestamp acumuladoDe = a.de();
        List<Movimento> movimento = List.of(
                movimento("Candidaturas submetidas", a, anterior, x -> repositorio.candidaturas(a, x.dePeriodo(), x.atePeriodo()),
                        repositorio.candidaturas(a, acumuladoDe, a.atePeriodo())),
                movimento("Estágios iniciados", a, anterior, x -> repositorio.iniciados(a, x.periodoInicio(), x.periodoFim()),
                        repositorio.iniciados(a, a.inicio(), a.periodoFim())),
                movimento("Estágios concluídos", a, anterior, x -> repositorio.comEvento(a, "CONCLUIDO", x.dePeriodo(), x.atePeriodo()),
                        repositorio.comEvento(a, "CONCLUIDO", acumuladoDe, a.atePeriodo())),
                movimento("Estágios interrompidos", a, anterior, x -> repositorio.comEvento(a, "INTERROMPIDO", x.dePeriodo(), x.atePeriodo()),
                        repositorio.comEvento(a, "INTERROMPIDO", acumuladoDe, a.atePeriodo())),
                movimento("Vagas publicadas", a, anterior, x -> repositorio.vagasPublicadas(a, x.dePeriodo(), x.atePeriodo()),
                        repositorio.vagasPublicadas(a, acumuladoDe, a.atePeriodo())));

        List<EmCurso> emCurso = repositorio.estagiosEmCurso(a);
        return new Geral(emCurso.size(), (int) emCurso.stream().map(EmCurso::empresaId).distinct().count(),
                movimento.get(1).mes(), movimento.get(2).mes(), movimento.get(3).mes(), semEstagio, pendencias(a, hoje), porCurso,
                nomeMes(a.periodoInicio()), anterior == null ? null : nomeMes(anterior.periodoInicio()), movimento, entidades(emCurso));
    }

    private static Movimento movimento(String indicador, Ambito a, Ambito anterior, Function<Ambito, Integer> contar, int acumulado) {
        return new Movimento(indicador, contar.apply(a), anterior == null ? null : contar.apply(anterior), acumulado);
    }

    /** Por nome, com "Sem curso" no fim. */
    static int compararCursos(String x, String y) {
        boolean sx = RelatorioPautaService.SEM_CURSO.equals(x), sy = RelatorioPautaService.SEM_CURSO.equals(y);
        if (sx != sy) return sx ? 1 : -1;
        return x.compareTo(y);
    }

    static String nomeMes(LocalDate d) {
        String m = Formatos.mesLongo(d);
        return Character.toUpperCase(m.charAt(0)) + m.substring(1);
    }

    private List<Pendencia> pendencias(Ambito a, LocalDate hoje) {
        List<Pendencia> lista = new ArrayList<>();
        var documentos = repositorio.documentosPorValidar(a);
        if (!documentos.isEmpty()) {
            long estudantes = documentos.stream().map(RelatorioGeralRepository.DocumentoPendente::estudanteId).distinct().count();
            long dias = maisAntigo(documentos.stream().map(RelatorioGeralRepository.DocumentoPendente::submetido).toList(), hoje);
            lista.add(new Pendencia(DOCUMENTOS, documentos.size(), estudantes == 1 ? "1 estudante" : estudantes + " estudantes", dias,
                    dias > DIAS_ALTA));
        }
        var semOrientador = repositorio.semOrientador(a);
        if (!semOrientador.isEmpty()) {
            lista.add(new Pendencia(SEM_ORIENTADOR, semOrientador.size(), "Por atribuir",
                    maisAntigo(semOrientador.stream().map(RelatorioGeralRepository.SemOrientador::confirmado).toList(), hoje),
                    semOrientador.stream().anyMatch(RelatorioGeralRepository.SemOrientador::emCurso)));
        }
        List<PorClassificar> relatorios = repositorio.relatoriosPorClassificar(a);
        if (!relatorios.isEmpty()) {
            long dias = maisAntigo(relatorios.stream().map(PorClassificar::entregue).toList(), hoje);
            lista.add(new Pendencia(RELATORIOS, relatorios.size(), nomes(relatorios), dias, dias > DIAS_RELATORIO));
        }
        var interrupcoes = repositorio.pedidosInterrupcao(a);
        if (!interrupcoes.isEmpty()) {
            long dias = maisAntigo(interrupcoes.stream().map(RelatorioGeralRepository.PedidoInterrupcao::criado).toList(), hoje);
            var primeiro = interrupcoes.getFirst();
            lista.add(new Pendencia(INTERRUPCOES, interrupcoes.size(),
                    interrupcoes.size() == 1 ? primeiro.estudante() + " — " + primeiro.entidade() : interrupcoes.size() + " estudantes",
                    dias, dias > DIAS_ALTA));
        }
        List<Instant> externos = repositorio.pedidosExternos(a);
        if (!externos.isEmpty()) {
            long dias = maisAntigo(externos, hoje);
            lista.add(new Pendencia(EXTERNOS, externos.size(), "Pedidos de estudantes", dias, dias > DIAS_ALTA));
        }
        return lista;
    }

    /** Os orientadores dos relatórios, até três, por ordem de entrega ("Sem orientador" se não tiver). */
    private static String nomes(List<PorClassificar> relatorios) {
        List<String> nomes = new ArrayList<>(new LinkedHashSet<>(relatorios.stream()
                .map(r -> r.orientador() == null ? "Sem orientador" : r.orientador()).toList()));
        if (nomes.size() <= 3) {
            return String.join(", ", nomes);
        }
        return String.join(", ", nomes.subList(0, 3)) + " e mais " + (nomes.size() - 3);
    }

    static long maisAntigo(List<Instant> instantes, LocalDate hoje) {
        return instantes.stream().filter(Objects::nonNull).map(Formatos::dia).min(Comparator.naturalOrder())
                .map(d -> ChronoUnit.DAYS.between(d, hoje)).orElse(0L);
    }

    private static List<CursoSituacao> porCurso(List<LinhaMapa> alunos) {
        Map<String, int[]> m = new LinkedHashMap<>();
        for (LinhaMapa l : alunos) {
            int[] c = m.computeIfAbsent(l.curso(), k -> new int[5]);
            switch (l.estado()) {
                case "Em preparação" -> c[0]++;
                case "Em curso" -> c[1]++;
                case "Concluído", "Reprovado" -> c[2]++;
                case "Desistente" -> c[3]++;
                default -> c[4]++;
            }
        }
        return m.entrySet().stream().map(e -> new CursoSituacao(e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2],
                e.getValue()[3], e.getValue()[4])).toList();
    }

    private List<EntidadeTop> entidades(List<EmCurso> emCurso) {
        if (emCurso.isEmpty()) {
            return List.of();
        }
        Map<Long, List<EmCurso>> porEmpresa = emCurso.stream().collect(Collectors.groupingBy(EmCurso::empresaId));
        List<List<EmCurso>> top = porEmpresa.values().stream()
                .sorted(Comparator.<List<EmCurso>>comparingInt(List::size).reversed().thenComparing(l -> l.getFirst().empresa()))
                .limit(ENTIDADES).toList();
        List<Long> empresas = top.stream().map(l -> l.getFirst().empresaId()).toList();
        List<Long> estagios = top.stream().flatMap(List::stream).map(EmCurso::estagioId).toList();
        Map<Long, Integer> vagas = repositorio.vagasAbertas(empresas);
        Map<Long, Integer> registos = repositorio.registosPorValidar(estagios);
        Map<Long, AcompanhamentoResponse> acomp = acompanhamento.dosEstagios(estagios).stream()
                .collect(Collectors.toMap(AcompanhamentoResponse::estagioId, Function.identity()));
        return top.stream().map(l -> {
            long empresa = l.getFirst().empresaId();
            var assiduidades = l.stream().map(s -> acomp.get(s.estagioId()))
                    .filter(r -> r != null && !r.semAcompanhamento() && r.assiduidade() != null).mapToDouble(AcompanhamentoResponse::assiduidade)
                    .average();
            return new EntidadeTop(l.getFirst().empresa(), l.size(), vagas.getOrDefault(empresa, 0),
                    assiduidades.isPresent() ? (int) Math.round(assiduidades.getAsDouble()) : null,
                    l.stream().mapToInt(s -> registos.getOrDefault(s.estagioId(), 0)).sum());
        }).toList();
    }
}
