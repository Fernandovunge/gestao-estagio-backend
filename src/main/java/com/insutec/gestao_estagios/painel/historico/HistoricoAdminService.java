package com.insutec.gestao_estagios.painel.historico;

import com.insutec.gestao_estagios.painel.dto.HistoricoAdminResponse;
import com.insutec.gestao_estagios.painel.dto.HistoricoAdminResponse.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Histórico do ADMIN: meses guardados em {@code historico_mes}; o mês corrente, e um mês fechado ainda por guardar,
 * calculados no momento; meses antes da primeira conta ou empresa sem dados.
 */
@Service
public class HistoricoAdminService {

    private static final List<Integer> PERIODOS = List.of(6, 12, 24);

    private final HistoricoMesRepository repositorio;
    private final CalculoMes calculo;
    private final HistoricoMensalJob job;
    private final JdbcTemplate jdbc;
    private final Clock relogio;

    public HistoricoAdminService(HistoricoMesRepository repositorio, CalculoMes calculo, HistoricoMensalJob job,
                                 JdbcTemplate jdbc, Clock relogio) {
        this.repositorio = repositorio;
        this.calculo = calculo;
        this.job = job;
        this.jdbc = jdbc;
        this.relogio = relogio;
    }

    @Transactional(readOnly = true)
    public HistoricoAdminResponse historico(int meses) {
        if (!PERIODOS.contains(meses)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O período tem de ser 6, 12 ou 24 meses.");
        }
        Instant agora = Instant.now(relogio);
        YearMonth corrente = YearMonth.from(agora.atZone(CalculoMes.LUANDA));
        YearMonth primeiro = corrente.minusMonths(meses - 1L);
        Optional<YearMonth> inicioDados = job.primeiroMes();
        Map<YearMonth, MesHistorico> guardados = repositorio.entre(primeiro, corrente.minusMonths(1)).stream()
                .collect(Collectors.toMap(MesHistorico::mes, Function.identity()));

        List<MesHistorico> calculados = new ArrayList<>();
        List<Mes> lista = new ArrayList<>();
        for (YearMonth m = primeiro; !m.isAfter(corrente); m = m.plusMonths(1)) {
            MesHistorico h = guardados.get(m);
            if (h == null && inicioDados.isPresent() && !m.isBefore(inicioDados.get())) {
                h = calculo.calcular(m, agora);
            }
            if (h != null) {
                calculados.add(h);
            }
            lista.add(mes(m, !m.equals(corrente), h));
        }
        return new HistoricoAdminResponse(lista, resumo(calculados, primeiro, meses),
                repositorio.primeiroCompleto().map(YearMonth::toString).orElse(null));
    }

    private static Mes mes(YearMonth m, boolean fechado, MesHistorico h) {
        if (h == null) {
            return new Mes(m.toString(), fechado, null, null, null, null, null, null, null);
        }
        return new Mes(m.toString(), fechado, new Contas(h.contasEstudantes(), h.contasEmpresas(), h.contasOutras()),
                new Empresas(h.empresasRegistadas(), h.empresasAprovadas()), h.entradas(), h.falhasLogin(), h.bloqueios(),
                h.emailsEnviados(), h.emailsFalhados());
    }

    private Resumo resumo(List<MesHistorico> ms, YearMonth primeiro, int meses) {
        Integer contas = ms.isEmpty() ? null
                : ms.stream().mapToInt(h -> h.contasEstudantes() + h.contasEmpresas() + h.contasOutras()).sum();
        Integer aprovadas = ms.isEmpty() ? null : ms.stream().mapToInt(MesHistorico::empresasAprovadas).sum();
        BigDecimal dias = ms.stream().map(MesHistorico::diasAprovacaoSoma).reduce(BigDecimal.ZERO, BigDecimal::add);
        Double mediaDias = aprovadas == null || aprovadas == 0 ? null
                : dias.divide(BigDecimal.valueOf(aprovadas), 1, RoundingMode.HALF_UP).doubleValue();
        Integer enviados = soma(ms, MesHistorico::emailsEnviados);
        Integer falhados = soma(ms, MesHistorico::emailsFalhados);
        int tentados = (enviados == null ? 0 : enviados) + (falhados == null ? 0 : falhados);
        Double percentagem = tentados == 0 ? null
                : BigDecimal.valueOf(falhados == null ? 0 : falhados * 100L)
                        .divide(BigDecimal.valueOf(tentados), 1, RoundingMode.HALF_UP).doubleValue();
        return new Resumo(contas, periodoAnterior(primeiro, meses), aprovadas, mediaDias, soma(ms, MesHistorico::falhasLogin),
                pico(ms), soma(ms, MesHistorico::entradas), soma(ms, MesHistorico::bloqueios), enviados, falhados, percentagem);
    }

    private static Integer soma(List<MesHistorico> ms, Function<MesHistorico, Integer> campo) {
        List<Integer> v = ms.stream().map(campo).filter(Objects::nonNull).toList();
        return v.isEmpty() ? null : v.stream().mapToInt(Integer::intValue).sum();
    }

    /** O mês com mais falhas (o mais recente em empate); {@code null} sem falhas. */
    private static PicoFalhas pico(List<MesHistorico> ms) {
        MesHistorico melhor = null;
        for (MesHistorico h : ms) {
            if (h.falhasLogin() != null && h.falhasLogin() > 0
                    && (melhor == null || h.falhasLogin() >= melhor.falhasLogin())) {
                melhor = h;
            }
        }
        return melhor == null ? null : new PicoFalhas(melhor.mes().toString(), melhor.falhasLogin(), melhor.bloqueios());
    }

    /** Contas criadas nos {@code meses} imediatamente antes do período; {@code null} se não houver contas antes. */
    private Integer periodoAnterior(YearMonth primeiro, int meses) {
        Timestamp inicio = Timestamp.from(CalculoMes.inicio(primeiro));
        Timestamp antes = Timestamp.from(CalculoMes.inicio(primeiro.minusMonths(meses)));
        Integer[] r = jdbc.queryForObject("""
                select count(*) filter (where criado_em < ?), count(*) filter (where criado_em >= ? and criado_em < ?)
                from usuario
                """, (rs, i) -> new Integer[]{rs.getInt(1), rs.getInt(2)}, inicio, antes, inicio);
        return r[0] == 0 ? null : r[1];
    }
}
