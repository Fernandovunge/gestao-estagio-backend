package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa;

import com.insutec.gestao_estagios.estagios.dto.AcompanhamentoResponse;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.service.AcompanhamentoService;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa.LinhaEstagio;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa.LinhaMovimento;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa.LinhaVaga;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa.Pendencia;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.sql.Timestamp;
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
 * Recolhe os dados do relatório da empresa (spec 2026-12-04, secção 4.1). Os dias contam pela hora de Luanda; as pendências
 * são as que estão em aberto agora e a antiguidade/prazo conta a partir do último dia do período.
 */
@Service
public class RelatorioEmpresaService {

    /** O limite que o painel já usa para "em risco" (AcompanhamentoService). */
    public static final double ASSIDUIDADE_MINIMA = 85.0;
    private static final int PROXIMAS_DIAS = 7;

    private final JdbcTemplate jdbc;
    private final AcompanhamentoService acompanhamento;
    private final Clock relogio;

    public RelatorioEmpresaService(JdbcTemplate jdbc, AcompanhamentoService acompanhamento, Clock relogio) {
        this.jdbc = jdbc;
        this.acompanhamento = acompanhamento;
        this.relogio = relogio;
    }

    @Transactional(readOnly = true)
    public RelatorioEmpresa recolher(Long empresaId, LocalDate de, LocalDate ate) {
        Map<String, Object> empresa = jdbc.queryForList("select nome, nif from empresa where id = ?", empresaId).stream()
                .findFirst().orElseThrow(() -> new RecursoNaoEncontradoException("Empresa não encontrada."));
        List<AcompanhamentoResponse> estagios = acompanhamento.daEmpresa(empresaId);

        List<Pendencia> pendencias = new ArrayList<>();
        int[] proximas = {0};
        candidaturasSemResposta(empresaId, ate, pendencias);
        ofertasSemResposta(empresaId, ate, pendencias, proximas);
        estagiosPorPreparar(estagios, ate, pendencias, proximas);
        diarioPorValidar(empresaId, ate, pendencias);
        fichasPorPreencher(estagios, ate, pendencias, proximas);

        long dias = ChronoUnit.DAYS.between(de, ate) + 1;
        LocalDate antDe = de.minusDays(dias);
        LocalDate antAte = de.minusDays(1);
        LocalDate anoInicio = inicioAnoLetivo(ate);
        List<LinhaMovimento> movimento = List.of(
                linha("Candidaturas recebidas", (a, b) -> candidaturasRecebidas(empresaId, a, b), de, ate, antDe, antAte, anoInicio),
                linha("Estágios iniciados", (a, b) -> iniciados(empresaId, a, b), de, ate, antDe, antAte, anoInicio),
                linha("Estágios concluídos", (a, b) -> eventos(empresaId, "CONCLUIDO", a, b), de, ate, antDe, antAte, anoInicio),
                linha("Estágios interrompidos", (a, b) -> eventos(empresaId, "INTERROMPIDO", a, b), de, ate, antDe, antAte, anoInicio),
                new LinhaMovimento("Vagas publicadas / encerradas", vagasMov(empresaId, de, ate), vagasMov(empresaId, antDe, antAte),
                        anoInicio == null ? "—" : vagasMov(empresaId, anoInicio, ate)));

        List<LinhaEstagio> linhas = linhasEstagio(estagios, de, ate);
        RelatorioEmpresa.Sintese sintese = new RelatorioEmpresa.Sintese(
                (int) estagios.stream().filter(e -> e.estado() == EstadoEstagio.EM_CURSO).count(),
                iniciados(empresaId, de, ate), eventos(empresaId, "CONCLUIDO", de, ate), eventos(empresaId, "INTERROMPIDO", de, ate),
                pendencias.size(), proximas[0]);
        return new RelatorioEmpresa(empresaId, (String) empresa.get("nome"), (String) empresa.get("nif"), de, ate,
                Instant.now(relogio), sintese, pendencias, linhas, movimento, vagas(empresaId));
    }

    // --- Pendências ---------------------------------------------------------------------------------------------

    private void candidaturasSemResposta(Long empresaId, LocalDate ate, List<Pendencia> saida) {
        jdbc.query("""
                select v.titulo, count(*) as n, min(c.submetida_em) as primeira
                from candidatura c join vaga v on v.id = c.vaga_id
                where v.empresa_id = ? and c.estado = 'SUBMETIDA'
                group by v.id, v.titulo order by min(c.submetida_em), v.titulo
                """, rs -> {
            long d = ChronoUnit.DAYS.between(dia(rs.getTimestamp("primeira").toInstant()), ate);
            saida.add(new Pendencia("Candidaturas sem resposta (" + rs.getInt("n") + ")", "Vaga " + rs.getString("titulo"),
                    ha(d), d > 5));
        }, empresaId);
    }

    private void ofertasSemResposta(Long empresaId, LocalDate ate, List<Pendencia> saida, int[] proximas) {
        jdbc.query("""
                select u.nome_completo, v.titulo, c.prazo_resposta
                from candidatura c join vaga v on v.id = c.vaga_id join usuario u on u.id = c.estudante_id
                where v.empresa_id = ? and c.estado = 'APROVADA' and c.prazo_resposta is not null
                order by c.prazo_resposta
                """, rs -> {
            LocalDate prazo = dia(rs.getTimestamp("prazo_resposta").toInstant());
            long d = ChronoUnit.DAYS.between(ate, prazo);
            if (d <= PROXIMAS_DIAS) {
                proximas[0]++;
            }
            saida.add(new Pendencia("Oferta de estágio sem resposta do candidato",
                    rs.getString("nome_completo") + " — " + rs.getString("titulo"), "Expira a " + data(prazo), d <= 2));
        }, empresaId);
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
        jdbc.query("""
                select su.nome_completo, count(*) as n, min(r.submetido_em) as primeiro
                from registo_diario r join estagio e on e.id = r.estagio_id join usuario su on su.id = e.supervisor_id
                where e.empresa_id = ? and r.estado = 'SUBMETIDO'
                group by su.id, su.nome_completo order by min(r.submetido_em), su.nome_completo
                """, rs -> {
            Timestamp primeiro = rs.getTimestamp("primeiro");
            long d = primeiro == null ? 0 : Math.max(0, ChronoUnit.DAYS.between(dia(primeiro.toInstant()), ate));
            saida.add(new Pendencia("Registos de diário por validar (" + rs.getInt("n") + ")",
                    "Supervisor(a) " + rs.getString("nome_completo"), ha(d), d > 3));
        }, empresaId);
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

    // --- Estágios em curso --------------------------------------------------------------------------------------

    private List<LinhaEstagio> linhasEstagio(List<AcompanhamentoResponse> estagios, LocalDate de, LocalDate ate) {
        List<AcompanhamentoResponse> emCurso = estagios.stream().filter(e -> e.estado() == EstadoEstagio.EM_CURSO).toList();
        if (emCurso.isEmpty()) {
            return List.of();
        }
        List<Long> ids = emCurso.stream().map(AcompanhamentoResponse::estagioId).toList();
        String marcas = String.join(",", ids.stream().map(i -> "?").toList());
        Map<Long, int[]> atividades = new HashMap<>();
        List<Object> args = new ArrayList<>();
        args.add(Date.valueOf(ate));
        args.addAll(ids);
        jdbc.query("""
                select estagio_id, estado, prazo from atividade
                where estado <> 'CANCELADA' and prazo <= ? and estagio_id in (%s)
                """.formatted(marcas), rs -> {
            int[] c = atividades.computeIfAbsent(rs.getLong("estagio_id"), k -> new int[2]);
            c[0]++;
            String estado = rs.getString("estado");
            LocalDate prazo = rs.getDate("prazo").toLocalDate();
            if ("NAO_ENTREGUE".equals(estado)
                    || (("POR_SUBMETER".equals(estado) || "EM_EXECUCAO".equals(estado)) && prazo.isBefore(ate))) {
                c[1]++;
            }
        }, args.toArray());
        Map<Long, LocalDate> inicioEfetivo = new HashMap<>();
        jdbc.query("select id, inicio_efetivo from estagio where id in (%s)".formatted(marcas), rs -> {
            Date d = rs.getDate("inicio_efetivo");
            if (d != null) {
                inicioEfetivo.put(rs.getLong("id"), d.toLocalDate());
            }
        }, ids.toArray());

        List<LinhaEstagio> linhas = new ArrayList<>();
        for (AcompanhamentoResponse e : emCurso) {
            int[] c = atividades.getOrDefault(e.estagioId(), new int[2]);
            LocalDate ini = inicioEfetivo.get(e.estagioId());
            String obs;
            if (e.assiduidade() != null && e.assiduidade() < ASSIDUIDADE_MINIMA) {
                obs = "Assiduidade abaixo de 85 %";
            } else if (c[1] > 0) {
                obs = c[1] + (c[1] == 1 ? " atividade fora do prazo" : " atividades fora do prazo");
            } else if (ini != null && !ini.isBefore(de) && !ini.isAfter(ate)) {
                obs = "Iniciado a " + diaMes(ini);
            } else {
                obs = "—";
            }
            linhas.add(new LinhaEstagio(nome(e), e.supervisor() == null ? "—" : e.supervisor().nome(), e.assiduidade(),
                    c[0] - c[1], c[0], e.registosPorValidar(), obs));
        }
        return linhas;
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

    private LocalDate inicioAnoLetivo(LocalDate ate) {
        List<Date> d = jdbc.queryForList("select inicio from ano_letivo where ativo and inicio <= ? order by inicio desc limit 1",
                Date.class, Date.valueOf(ate));
        return d.isEmpty() ? null : d.get(0).toLocalDate();
    }

    private int candidaturasRecebidas(Long empresaId, LocalDate de, LocalDate ate) {
        return contar("""
                select count(*) from candidatura c join vaga v on v.id = c.vaga_id
                where v.empresa_id = ? and c.submetida_em >= ? and c.submetida_em < ?
                """, empresaId, de, ate);
    }

    private int iniciados(Long empresaId, LocalDate de, LocalDate ate) {
        Integer n = jdbc.queryForObject("""
                select count(*) from estagio where empresa_id = ? and not externo and inicio_efetivo between ? and ?
                """, Integer.class, empresaId, Date.valueOf(de), Date.valueOf(ate));
        return n == null ? 0 : n;
    }

    /**
     * Empresas que recebem o relatório semanal de [de, ate] (spec 2026-12-04, secção 5): aprovadas, ativas, com o envio
     * ligado e o responsável ativo, e com processos a decorrer — estágio em preparação ou em curso, estágio concluído ou
     * interrompido no período, vaga publicada ou candidatura por responder.
     */
    public List<DestinatarioSemanal> empresasComProcessos(LocalDate de, LocalDate ate) {
        return jdbc.query("""
                select e.id, e.nome, u.id as responsavel, u.email from empresa e join usuario u on u.id = e.usuario_responsavel_id
                where e.estado_aprovacao = 'APROVADA' and e.conta_ativa and e.relatorio_semanal and u.conta_ativa
                  and (exists (select 1 from estagio s where s.empresa_id = e.id and not s.externo
                                 and s.estado in ('EM_PREPARACAO', 'EM_CURSO'))
                    or exists (select 1 from estagio_historico h join estagio s on s.id = h.estagio_id
                               where s.empresa_id = e.id and not s.externo and h.evento in ('CONCLUIDO', 'INTERROMPIDO')
                                 and h.criado_em >= ? and h.criado_em < ?)
                    or exists (select 1 from vaga v where v.empresa_id = e.id and v.estado = 'PUBLICADA')
                    or exists (select 1 from candidatura c join vaga v on v.id = c.vaga_id
                               where v.empresa_id = e.id and c.estado = 'SUBMETIDA'))
                order by e.id
                """, (rs, i) -> new DestinatarioSemanal(rs.getLong("id"), rs.getString("nome"), rs.getLong("responsavel"),
                rs.getString("email")), ts(inicio(de)), ts(inicio(ate.plusDays(1))));
    }

    /** Uma empresa a quem sai o relatório semanal e o responsável que o recebe. */
    public record DestinatarioSemanal(long empresaId, String nome, long responsavelId, String email) {
    }

    private int eventos(Long empresaId, String evento, LocalDate de, LocalDate ate) {
        Integer n = jdbc.queryForObject("""
                select count(distinct h.estagio_id) from estagio_historico h join estagio e on e.id = h.estagio_id
                where e.empresa_id = ? and not e.externo and h.evento = ? and h.criado_em >= ? and h.criado_em < ?
                """, Integer.class, empresaId, evento, ts(inicio(de)), ts(inicio(ate.plusDays(1))));
        return n == null ? 0 : n;
    }

    private String vagasMov(Long empresaId, LocalDate de, LocalDate ate) {
        int publicadas = contar("select count(*) from vaga where empresa_id = ? and data_publicacao >= ? and data_publicacao < ?",
                empresaId, de, ate);
        int encerradas = contar("select count(*) from vaga where empresa_id = ? and encerrada_em >= ? and encerrada_em < ?",
                empresaId, de, ate);
        return publicadas + " / " + encerradas;
    }

    private int contar(String sql, Long empresaId, LocalDate de, LocalDate ate) {
        Integer n = jdbc.queryForObject(sql, Integer.class, empresaId, ts(inicio(de)), ts(inicio(ate.plusDays(1))));
        return n == null ? 0 : n;
    }

    // --- Vagas abertas -------------------------------------------------------------------------------------------

    private List<LinhaVaga> vagas(Long empresaId) {
        return jdbc.query("""
                select v.titulo, v.numero_vagas,
                       count(c.id) as candidaturas,
                       count(en.candidatura_id) as entrevistas,
                       count(c.id) filter (where c.estado in ('APROVADA', 'CONFIRMADA', 'RECUSADA', 'EXPIRADA')
                           or exists (select 1 from historico_candidatura h where h.candidatura_id = c.id and h.estado_novo = 'APROVADA')) as ofertas,
                       count(c.id) filter (where c.estado = 'CONFIRMADA') as aceitacoes
                from vaga v
                left join candidatura c on c.vaga_id = v.id
                left join entrevista en on en.candidatura_id = c.id
                where v.empresa_id = ? and v.estado = 'PUBLICADA'
                group by v.id, v.titulo, v.numero_vagas order by v.titulo
                """, (rs, i) -> new LinhaVaga(rs.getString("titulo"), rs.getInt("candidaturas"), rs.getInt("entrevistas"),
                rs.getInt("ofertas"), rs.getInt("aceitacoes"), Math.max(0, rs.getInt("numero_vagas") - rs.getInt("aceitacoes"))), empresaId);
    }

    // --- Auxiliares ----------------------------------------------------------------------------------------------

    private static String nome(AcompanhamentoResponse e) {
        return e.estudante() == null || e.estudante().nome() == null ? "—" : e.estudante().nome();
    }

    private static String ha(long d) {
        return "Pendentes há " + dias(d);
    }

    private static String dias(long d) {
        return d + (d == 1 ? " dia" : " dias");
    }

    private static Timestamp ts(Instant i) {
        return Timestamp.from(i);
    }
}
