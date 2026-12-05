package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.documento.Formatos;

import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa;

import com.insutec.gestao_estagios.estagios.dto.AcompanhamentoResponse;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.service.AcompanhamentoService;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa.LinhaEstagio;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa.LinhaMovimento;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa.LinhaVaga;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa.Pendencia;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioEmpresaRepository;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioEmpresaRepository.DestinatarioSemanal;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.insutec.gestao_estagios.relatorios.documento.Formatos.data;
import static com.insutec.gestao_estagios.relatorios.documento.Formatos.dia;
import static com.insutec.gestao_estagios.relatorios.documento.Formatos.diaMes;
import static com.insutec.gestao_estagios.relatorios.documento.Formatos.inicio;

/**
 * Monta os dados do relatório da empresa (spec 2026-12-04, secção 4.1) a partir das consultas do
 * {@link RelatorioEmpresaRepository}. Os dias contam pela hora de Luanda; as pendências são as que estão em aberto agora e a
 * antiguidade/prazo conta até ao dia da emissão.
 */
@Service
public class RelatorioEmpresaService {

    /** O limite que o painel já usa para "em risco" (AcompanhamentoService). */
    public static final double ASSIDUIDADE_MINIMA = 85.0;
    private static final int PROXIMAS_DIAS = 7;

    private final RelatorioEmpresaRepository repositorio;
    private final AcompanhamentoService acompanhamento;
    private final Clock relogio;

    public RelatorioEmpresaService(RelatorioEmpresaRepository repositorio, AcompanhamentoService acompanhamento, Clock relogio) {
        this.repositorio = repositorio;
        this.acompanhamento = acompanhamento;
        this.relogio = relogio;
    }

    @Transactional(readOnly = true)
    public RelatorioEmpresa recolher(Long empresaId, LocalDate de, LocalDate ate) {
        RelatorioEmpresaRepository.Empresa empresa = repositorio.empresa(empresaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Empresa não encontrada."));
        List<AcompanhamentoResponse> estagios = acompanhamento.daEmpresa(empresaId);

        List<Pendencia> pendencias = new ArrayList<>();
        int[] proximas = {0};
        // As pendências são as que estão em aberto agora: a antiguidade e os prazos contam até ao dia da emissão.
        LocalDate hoje = Formatos.dia(relogio.instant());
        candidaturasSemResposta(empresaId, hoje, pendencias);
        ofertasSemResposta(empresaId, hoje, pendencias, proximas);
        estagiosPorPreparar(estagios, hoje, pendencias, proximas);
        diarioPorValidar(empresaId, hoje, pendencias);
        fichasPorPreencher(estagios, hoje, pendencias, proximas);

        long dias = ChronoUnit.DAYS.between(de, ate) + 1;
        LocalDate antDe = de.minusDays(dias);
        LocalDate antAte = de.minusDays(1);
        LocalDate anoInicio = repositorio.inicioAnoLetivoAtivo(ate).orElse(null);
        List<LinhaMovimento> movimento = List.of(
                linha("Candidaturas recebidas", (a, b) -> repositorio.candidaturasRecebidas(empresaId, inicio(a), fimExclusivo(b)),
                        de, ate, antDe, antAte, anoInicio),
                linha("Estágios iniciados", (a, b) -> repositorio.estagiosIniciados(empresaId, a, b), de, ate, antDe, antAte, anoInicio),
                linha("Estágios concluídos", (a, b) -> eventos(empresaId, "CONCLUIDO", a, b), de, ate, antDe, antAte, anoInicio),
                linha("Estágios interrompidos", (a, b) -> eventos(empresaId, "INTERROMPIDO", a, b), de, ate, antDe, antAte, anoInicio),
                new LinhaMovimento("Vagas publicadas / encerradas", vagasMov(empresaId, de, ate), vagasMov(empresaId, antDe, antAte),
                        anoInicio == null ? "—" : vagasMov(empresaId, anoInicio, ate)));

        List<LinhaEstagio> linhas = linhasEstagio(empresaId, estagios, de, ate);
        RelatorioEmpresa.Sintese sintese = new RelatorioEmpresa.Sintese(
                (int) estagios.stream().filter(e -> e.estado() == EstadoEstagio.EM_CURSO).count(),
                repositorio.estagiosIniciados(empresaId, de, ate), eventos(empresaId, "CONCLUIDO", de, ate),
                eventos(empresaId, "INTERROMPIDO", de, ate), pendencias.size(), proximas[0]);
        return new RelatorioEmpresa(empresaId, empresa.nome(), empresa.nif(), de, ate,
                Instant.now(relogio), sintese, pendencias, linhas, movimento, vagas(empresaId));
    }

    /** As empresas que recebem o relatório semanal de [de, ate] (spec 2026-12-04, secção 5). */
    @Transactional(readOnly = true)
    public List<DestinatarioSemanal> empresasComProcessos(LocalDate de, LocalDate ate) {
        return repositorio.empresasComProcessos(inicio(de), fimExclusivo(ate));
    }

    // --- Pendências ---------------------------------------------------------------------------------------------

    private void candidaturasSemResposta(Long empresaId, LocalDate ate, List<Pendencia> saida) {
        for (var c : repositorio.candidaturasPorResponder(empresaId)) {
            long d = ChronoUnit.DAYS.between(dia(c.primeira()), ate);
            saida.add(new Pendencia("Candidaturas sem resposta (" + c.total() + ")", "Vaga " + c.vaga(), ha(d), d > 5));
        }
    }

    private void ofertasSemResposta(Long empresaId, LocalDate ate, List<Pendencia> saida, int[] proximas) {
        for (var o : repositorio.ofertasPorResponder(empresaId)) {
            LocalDate prazo = dia(o.prazo());
            long d = ChronoUnit.DAYS.between(ate, prazo);
            if (d <= PROXIMAS_DIAS) {
                proximas[0]++;
            }
            saida.add(new Pendencia("Oferta de estágio sem resposta do candidato", o.estudante() + " — " + o.vaga(),
                    "Expira a " + data(prazo), d <= 2));
        }
    }

    private static void estagiosPorPreparar(List<AcompanhamentoResponse> estagios, LocalDate ate, List<Pendencia> saida, int[] proximas) {
        for (AcompanhamentoResponse e : estagios) {
            if (e.estado() != EstadoEstagio.EM_PREPARACAO || e.pendencias().isEmpty() || e.dataInicio() == null) {
                continue;
            }
            long d = ChronoUnit.DAYS.between(ate, e.dataInicio());
            if (d > PROXIMAS_DIAS) {
                continue;
            }
            proximas[0]++;
            saida.add(new Pendencia("Estágio em preparação com pendências",
                    nome(e) + " — início a " + diaMes(e.dataInicio()),
                    d < 0 ? "Início ultrapassado há " + dias(-d) : d + (d == 1 ? " dia" : " dias") + " até ao início", d <= 2));
        }
    }

    private void diarioPorValidar(Long empresaId, LocalDate ate, List<Pendencia> saida) {
        for (var r : repositorio.diarioPorValidar(empresaId)) {
            long d = r.primeiro() == null ? 0 : Math.max(0, ChronoUnit.DAYS.between(dia(r.primeiro()), ate));
            saida.add(new Pendencia("Registos de diário por validar (" + r.total() + ")", "Supervisor(a) " + r.supervisor(), ha(d), d > 3));
        }
    }

    private static void fichasPorPreencher(List<AcompanhamentoResponse> estagios, LocalDate ate, List<Pendencia> saida, int[] proximas) {
        for (AcompanhamentoResponse e : estagios) {
            if (e.estado() != EstadoEstagio.CONCLUIDO || !Boolean.FALSE.equals(e.fichaSubmetida())) {
                continue;
            }
            if (e.prazoFicha() != null && ChronoUnit.DAYS.between(ate, e.prazoFicha()) <= PROXIMAS_DIAS) {
                proximas[0]++;
            }
            saida.add(new Pendencia("Ficha de avaliação por preencher", nome(e),
                    e.prazoFicha() == null ? "—" : "Prazo a " + diaMes(e.prazoFicha()), false));
        }
    }

    // --- Estagiários por área ---------------------------------------------------------------------------------

    /** Ordem dos estados dentro de cada área. */
    private static final List<EstadoEstagio> ORDEM = List.of(EstadoEstagio.EM_CURSO, EstadoEstagio.EM_PREPARACAO,
            EstadoEstagio.CONCLUIDO, EstadoEstagio.INTERROMPIDO);
    public static final String SEM_AREA = "Sem área indicada";

    /** Os estágios em preparação e em curso, e os que terminaram no período, por área, estado e nome. */
    private List<LinhaEstagio> linhasEstagio(Long empresaId, List<AcompanhamentoResponse> estagios, LocalDate de, LocalDate ate) {
        java.util.Set<Long> terminados = repositorio.terminadosEntre(empresaId, inicio(de), fimExclusivo(ate));
        List<AcompanhamentoResponse> doPeriodo = estagios.stream()
                .filter(e -> e.estado() == EstadoEstagio.EM_CURSO || e.estado() == EstadoEstagio.EM_PREPARACAO
                        || (ORDEM.contains(e.estado()) && terminados.contains(e.estagioId())))
                .toList();
        if (doPeriodo.isEmpty()) {
            return List.of();
        }
        List<Long> ids = doPeriodo.stream().map(AcompanhamentoResponse::estagioId).toList();
        Map<Long, int[]> atividades = new HashMap<>();
        for (var a : repositorio.atividadesComPrazoAte(ids, ate)) {
            int[] c = atividades.computeIfAbsent(a.estagioId(), k -> new int[2]);
            c[0]++;
            if ("NAO_ENTREGUE".equals(a.estado())
                    || (("POR_SUBMETER".equals(a.estado()) || "EM_EXECUCAO".equals(a.estado())) && a.prazo().isBefore(ate))) {
                c[1]++;
            }
        }
        Map<Long, RelatorioEmpresaRepository.AreaEstagio> areas = repositorio.areas(ids);

        List<LinhaEstagio> linhas = new ArrayList<>();
        for (AcompanhamentoResponse e : doPeriodo) {
            RelatorioEmpresaRepository.AreaEstagio a = areas.get(e.estagioId());
            boolean emCurso = e.estado() == EstadoEstagio.EM_CURSO;
            String obs = emCurso ? observacao(e, atividades.getOrDefault(e.estagioId(), new int[2])[1], a == null ? null : a.inicio(), de, ate)
                    : "—";
            linhas.add(new LinhaEstagio(a == null || a.area() == null ? SEM_AREA : a.area(), nome(e), estagio(a),
                    e.supervisor() == null ? "—" : e.supervisor().nome(), a == null ? e.dataInicio() : a.inicio(),
                    a == null ? e.dataFim() : a.fim(), estado(e.estado()),
                    e.estado() == EstadoEstagio.EM_PREPARACAO ? null : e.assiduidade(), obs));
        }
        Map<String, Integer> ordem = new HashMap<>();
        ORDEM.forEach(x -> ordem.put(estado(x), ordem.size()));
        linhas.sort(java.util.Comparator.comparing((LinhaEstagio l) -> SEM_AREA.equals(l.area())).thenComparing(LinhaEstagio::area)
                .thenComparing(l -> ordem.getOrDefault(l.estado(), 9)).thenComparing(LinhaEstagio::estagiario));
        return linhas;
    }

    /** Assiduidade baixa, atividades fora do prazo e início no período, juntos; "—" sem nada a assinalar. */
    private static String observacao(AcompanhamentoResponse e, int foraDoPrazo, LocalDate ini, LocalDate de, LocalDate ate) {
        List<String> obs = new ArrayList<>();
        if (e.assiduidade() != null && e.assiduidade() < ASSIDUIDADE_MINIMA) {
            obs.add("Assiduidade abaixo de 85 %");
        }
        if (foraDoPrazo > 0) {
            obs.add(foraDoPrazo + (foraDoPrazo == 1 ? " atividade fora do prazo" : " atividades fora do prazo"));
        }
        if (obs.isEmpty() && ini != null && !ini.isBefore(de) && !ini.isAfter(ate)) {
            obs.add("Iniciado a " + diaMes(ini));
        }
        return obs.isEmpty() ? "—" : String.join("; ", obs);
    }

    private static String estagio(RelatorioEmpresaRepository.AreaEstagio a) {
        String vaga = a == null || a.vaga() == null ? "Estágio interno" : a.vaga();
        return a == null || a.departamento() == null || a.departamento().isBlank() ? vaga : vaga + " — " + a.departamento();
    }

    private static String estado(EstadoEstagio e) {
        return switch (e) {
            case EM_PREPARACAO -> "Em preparação";
            case EM_CURSO -> "Em curso";
            case CONCLUIDO -> "Concluído";
            case INTERROMPIDO -> "Interrompido";
        };
    }

    // --- Movimento -----------------------------------------------------------------------------------------------

    private interface Contagem {
        int contar(LocalDate de, LocalDate ate);
    }

    private static LinhaMovimento linha(String indicador, Contagem c, LocalDate de, LocalDate ate, LocalDate antDe, LocalDate antAte,
                                        LocalDate anoInicio) {
        return new LinhaMovimento(indicador, String.valueOf(c.contar(de, ate)), String.valueOf(c.contar(antDe, antAte)),
                anoInicio == null ? "—" : String.valueOf(c.contar(anoInicio, ate)));
    }

    private int eventos(Long empresaId, String evento, LocalDate de, LocalDate ate) {
        return repositorio.estagiosComEvento(empresaId, evento, inicio(de), fimExclusivo(ate));
    }

    private String vagasMov(Long empresaId, LocalDate de, LocalDate ate) {
        return repositorio.vagasPublicadas(empresaId, inicio(de), fimExclusivo(ate)) + " / "
                + repositorio.vagasEncerradas(empresaId, inicio(de), fimExclusivo(ate));
    }

    // --- Vagas abertas -------------------------------------------------------------------------------------------

    private List<LinhaVaga> vagas(Long empresaId) {
        return repositorio.vagasAbertas(empresaId).stream().map(v -> new LinhaVaga(v.titulo(), v.area() == null || v.area().isBlank() ? "—" : v.area(), v.candidaturas(), v.entrevistas(),
                v.ofertas(), v.aceitacoes(), Math.max(0, v.lugares() - v.aceitacoes()))).toList();
    }

    // --- Auxiliares ----------------------------------------------------------------------------------------------

    /** 00:00 de Luanda do dia a seguir: o fim exclusivo de um período que acaba em {@code dia}. */
    private static Instant fimExclusivo(LocalDate dia) {
        return inicio(dia.plusDays(1));
    }

    private static String nome(AcompanhamentoResponse e) {
        return e.estudante() == null || e.estudante().nome() == null ? "—" : e.estudante().nome();
    }

    private static String ha(long d) {
        return "Pendentes há " + dias(d);
    }

    private static String dias(long d) {
        return d + (d == 1 ? " dia" : " dias");
    }
}
