package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;

import com.insutec.gestao_estagios.relatorios.service.RelatorioPautaService.BlocoCurso;
import com.insutec.gestao_estagios.relatorios.service.RelatorioPautaService.LinhaPauta;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Os dados da Taxa de Aprovação e Aproveitamento: as contas da pauta ({@link RelatorioPautaService}) por curso no ano escolhido e
 * em até três anos letivos anteriores da instituição.
 */
@Component
public class RelatorioTaxaService {

    static final int ANOS_ANTERIORES = 3;

    /** {@code media} com 4 casas (arredonda-se ao mostrar); nula sem avaliados. */
    public record LinhaCurso(String curso, int avaliados, int aprovados, int reprovados, int desistentes, BigDecimal media) {

        /** Aprovados ÷ avaliados, em % inteiros; nula sem avaliados. */
        public Integer taxa() {
            return avaliados == 0 ? null : (int) Math.round(100.0 * aprovados / avaliados);
        }
    }

    /** A taxa e a média de um curso em cada ano de {@link Taxa#anos()} (pela mesma ordem). */
    public record Evolucao(String curso, List<LinhaCurso> porAno) {
    }

    /** {@code anos}: do mais antigo ao escolhido (o último). */
    public record Taxa(List<LinhaCurso> porCurso, List<String> anos, List<Evolucao> evolucao) {

        public LinhaCurso total() {
            int av = 0, ap = 0, rep = 0, des = 0;
            BigDecimal soma = BigDecimal.ZERO;
            for (LinhaCurso l : porCurso) {
                av += l.avaliados();
                ap += l.aprovados();
                rep += l.reprovados();
                des += l.desistentes();
                if (l.media() != null) soma = soma.add(l.media().multiply(BigDecimal.valueOf(l.avaliados())));
            }
            return new LinhaCurso("Total", av, ap, rep, des, av == 0 ? null : soma.divide(BigDecimal.valueOf(av), 1, RoundingMode.HALF_UP));
        }
    }

    private final RelatorioPautaService pauta;
    private final JdbcTemplate jdbc;

    public RelatorioTaxaService(RelatorioPautaService pauta, JdbcTemplate jdbc) {
        this.pauta = pauta;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Taxa recolher(Ambito a) {
        List<Ambito> anos = new ArrayList<>(jdbc.query("""
                select id, designacao, inicio, fim from ano_letivo where instituicao_id = ? and inicio < ?
                order by inicio desc limit ?
                """, (rs, i) -> new Ambito(a.instituicaoId(), rs.getLong("id"), rs.getString("designacao"),
                rs.getDate("inicio").toLocalDate(), rs.getDate("fim").toLocalDate(), null, a.cursoId(), a.cursoNome(),
                a.pedidoPor(), a.emitidoEm()), a.instituicaoId(), java.sql.Date.valueOf(a.inicio()), ANOS_ANTERIORES));
        java.util.Collections.reverse(anos);
        anos.add(a);

        List<Map<String, LinhaCurso>> porAno = new ArrayList<>();
        TreeSet<String> cursos = new TreeSet<>(RelatorioTaxaService::compararCursos);
        for (Ambito ano : anos) {
            Map<String, LinhaCurso> m = new LinkedHashMap<>();
            for (BlocoCurso b : pauta.recolher(ano)) {
                m.put(b.curso(), linha(b.curso(), b.linhas()));
                cursos.add(b.curso());
            }
            porAno.add(m);
        }
        List<Evolucao> evolucao = cursos.stream().map(c -> new Evolucao(c, porAno.stream()
                .map(m -> m.getOrDefault(c, new LinhaCurso(c, 0, 0, 0, 0, null))).toList())).toList();
        return new Taxa(List.copyOf(porAno.getLast().values()), anos.stream().map(Ambito::anoDesignacao).toList(), evolucao);
    }

    private static int compararCursos(String x, String y) {
        boolean sx = RelatorioPautaService.SEM_CURSO.equals(x), sy = RelatorioPautaService.SEM_CURSO.equals(y);
        if (sx != sy) return sx ? 1 : -1;
        return x.compareTo(y);
    }

    static LinhaCurso linha(String curso, List<LinhaPauta> linhas) {
        int av = 0, ap = 0, des = 0;
        BigDecimal soma = BigDecimal.ZERO;
        for (LinhaPauta l : linhas) {
            if (l.avaliado()) {
                av++;
                soma = soma.add(l.nota());
                if ("Aprovado".equals(l.resultado())) ap++;
            } else if ("Desistente".equals(l.resultado())) {
                des++;
            }
        }
        return new LinhaCurso(curso, av, ap, av - ap, des, av == 0 ? null : soma.divide(BigDecimal.valueOf(av), 4, RoundingMode.HALF_UP));
    }
}
