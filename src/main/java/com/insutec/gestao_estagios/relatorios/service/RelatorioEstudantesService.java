package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.estagios.dto.AcompanhamentoResponse;
import com.insutec.gestao_estagios.estagios.service.AcompanhamentoService;
import com.insutec.gestao_estagios.relatorios.documento.Formatos;
import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioEstudantesRepository;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioEstudantesRepository.Contagem;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioEstudantesRepository.EstagioAluno;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioSemEstagioRepository;
import com.insutec.gestao_estagios.relatorios.service.RelatorioDocumentacaoService.Documentacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioMapaService.LinhaMapa;
import com.insutec.gestao_estagios.relatorios.service.RelatorioPautaService.BlocoCurso;
import com.insutec.gestao_estagios.relatorios.service.RelatorioPautaService.LinhaPauta;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Monta o Relatório de Estudantes (spec 2026-12-04, secção 4.2, E) de um mês: situação dos estudantes inscritos (os do
 * mapa) por curso, os que requerem acompanhamento, a situação documental (a do Controlo de Documentação) e os resultados
 * do ano (os da pauta). Consultas no {@link RelatorioEstudantesRepository}.
 */
@Component
public class RelatorioEstudantesService {

    static final int DIAS_SEM_CANDIDATURA = 60;
    static final int RECUSAS = 2;

    public record CursoEstudantes(String curso, int inscritos, int semCandidatura, int emCandidatura, int comEstagio, int concluidos,
                                  int desistentes) {

        /** (Com estágio + concluídos) ÷ inscritos, em % inteiros; nula sem inscritos. */
        public Integer colocacao() {
            return inscritos == 0 ? null : (int) Math.round(100.0 * (comEstagio + concluidos) / inscritos);
        }
    }

    /** {@code alerta}: a vermelho (assiduidade abaixo do limite). */
    public record Situacao(String estudante, String numero, String curso, String situacao, LocalDate desde, boolean alerta) {
    }

    /** {@code media} com 4 casas; nula sem avaliados. */
    public record Resultado(String curso, int avaliados, BigDecimal media, int catorzeOuMais, int menosDeDez) {
    }

    public record Estudantes(int emPreparacao, int emCurso, List<CursoEstudantes> porCurso, List<Situacao> acompanhamento,
                             Documentacao documentacao, List<Resultado> resultados) {

        public CursoEstudantes total() {
            return new CursoEstudantes("Total", soma(CursoEstudantes::inscritos), soma(CursoEstudantes::semCandidatura),
                    soma(CursoEstudantes::emCandidatura), soma(CursoEstudantes::comEstagio), soma(CursoEstudantes::concluidos),
                    soma(CursoEstudantes::desistentes));
        }

        private int soma(java.util.function.ToIntFunction<CursoEstudantes> f) {
            return porCurso.stream().mapToInt(f).sum();
        }

        /** Estudantes distintos na lista de acompanhamento. */
        public int requeremAcompanhamento() {
            return (int) acompanhamento.stream().map(s -> s.numero() + "|" + s.estudante()).distinct().count();
        }
    }

    private final RelatorioEstudantesRepository repositorio;
    private final RelatorioSemEstagioRepository semEstagio;
    private final RelatorioMapaService mapa;
    private final RelatorioDocumentacaoService documentacao;
    private final RelatorioPautaService pauta;
    private final AcompanhamentoService acompanhamento;

    public RelatorioEstudantesService(RelatorioEstudantesRepository repositorio, RelatorioSemEstagioRepository semEstagio,
                                      RelatorioMapaService mapa, RelatorioDocumentacaoService documentacao, RelatorioPautaService pauta,
                                      AcompanhamentoService acompanhamento) {
        this.repositorio = repositorio;
        this.semEstagio = semEstagio;
        this.mapa = mapa;
        this.documentacao = documentacao;
        this.pauta = pauta;
        this.acompanhamento = acompanhamento;
    }

    @Transactional(readOnly = true)
    public Estudantes recolher(Ambito a) {
        LocalDate hoje = Formatos.dia(a.emitidoEm());
        List<LinhaMapa> alunos = mapa.recolher(a);
        Map<Long, RelatorioSemEstagioRepository.Situacao> candidaturas = semEstagio.situacoes(a);

        Map<String, int[]> porCurso = new LinkedHashMap<>();
        int emPreparacao = 0, emCurso = 0;
        List<Situacao> lista = new ArrayList<>();
        LocalDate alertas = RelatorioSemEstagioService.inicioAlertas(a);
        boolean semCandidaturaConta = ChronoUnit.DAYS.between(alertas, hoje) >= DIAS_SEM_CANDIDATURA;
        for (LinhaMapa l : alunos) {
            int[] c = porCurso.computeIfAbsent(l.curso(), k -> new int[6]);
            c[0]++;
            var s = candidaturas.get(l.estudanteId());
            int n = s == null ? 0 : s.candidaturas();
            switch (l.estado()) {
                case RelatorioMapaService.EM_BUSCA -> {
                    if (n == 0) {
                        c[1]++;
                        if (semCandidaturaConta) {
                            lista.add(new Situacao(l.estudante(), l.numero(), l.curso(), "Sem candidatura há " + DIAS_SEM_CANDIDATURA + " dias",
                                    alertas, false));
                        }
                    } else {
                        c[2]++;
                    }
                }
                case RelatorioMapaService.A_AGUARDAR -> c[2]++;
                case "Em preparação" -> {
                    c[3]++;
                    emPreparacao++;
                }
                case "Em curso" -> {
                    c[3]++;
                    emCurso++;
                }
                case "Desistente" -> c[5]++;
                default -> c[4]++;
            }
        }

        List<EstagioAluno> ativos = repositorio.emCursoComAcompanhamento(a);
        Map<Long, AcompanhamentoResponse> acomp = acompanhamento.dosEstagios(ativos.stream().map(EstagioAluno::estagioId).toList()).stream()
                .collect(Collectors.toMap(AcompanhamentoResponse::estagioId, Function.identity()));
        for (EstagioAluno e : ativos) {
            AcompanhamentoResponse r = acomp.get(e.estagioId());
            if (r != null && r.assiduidade() != null && r.assiduidade() < RelatorioHorasService.ASSIDUIDADE_MINIMA) {
                lista.add(new Situacao(e.estudante(), e.numero(), curso(e.curso()), "Assiduidade de " + Math.round(r.assiduidade()) + " %",
                        e.inicio(), true));
            }
        }
        repositorio.atividadesForaDoPrazo(a, hoje).forEach(c -> lista.add(situacao(c, "Atividades fora do prazo (" + c.n() + ")")));
        repositorio.documentosRejeitados(a).forEach(c -> lista.add(situacao(c, "Documentos rejeitados (" + c.n() + ")")));
        repositorio.interrompidos(a, a.periodoInicio(), a.periodoFim()).forEach(c -> lista.add(situacao(c, "Estágio interrompido")));
        repositorio.recusas(a, RECUSAS).forEach(c -> lista.add(situacao(c, "Oferta recusada (" + c.n() + ".ª vez)")));
        lista.sort(Comparator.comparing(Situacao::desde).thenComparing(Situacao::estudante));

        return new Estudantes(emPreparacao, emCurso,
                porCurso.entrySet().stream().map(x -> new CursoEstudantes(x.getKey(), x.getValue()[0], x.getValue()[1], x.getValue()[2],
                        x.getValue()[3], x.getValue()[4], x.getValue()[5])).toList(),
                lista, documentacao.recolher(a), resultados(pauta.recolher(a)));
    }

    private static String curso(String c) {
        return c == null ? RelatorioPautaService.SEM_CURSO : c;
    }

    private static Situacao situacao(Contagem c, String texto) {
        return new Situacao(c.estudante(), c.numero(), curso(c.curso()), texto, c.desde(), false);
    }

    private static List<Resultado> resultados(List<BlocoCurso> blocos) {
        List<Resultado> r = new ArrayList<>();
        for (BlocoCurso b : blocos) {
            var linha = RelatorioTaxaService.linha(b.curso(), b.linhas());
            if (linha.avaliados() == 0) {
                continue;
            }
            List<LinhaPauta> avaliados = b.linhas().stream().filter(LinhaPauta::avaliado).toList();
            r.add(new Resultado(b.curso(), linha.avaliados(), linha.media(),
                    (int) avaliados.stream().filter(l -> l.nota().compareTo(BigDecimal.valueOf(14)) >= 0).count(),
                    (int) avaliados.stream().filter(l -> l.nota().compareTo(BigDecimal.TEN) < 0).count()));
        }
        return r;
    }
}
