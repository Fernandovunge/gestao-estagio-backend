package com.insutec.gestao_estagios.painel.historico;

import com.insutec.gestao_estagios.notificacao.service.LimpezaNotificacoesJob;
import com.insutec.gestao_estagios.painel.service.PainelAdminService;
import com.insutec.gestao_estagios.seguranca.SegurancaProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;

/** Calcula os totais de um mês (dias de Luanda) a partir das tabelas de origem. */
@Component
public class CalculoMes {

    static final ZoneId LUANDA = ZoneId.of("Africa/Luanda");

    private final JdbcTemplate jdbc;
    private final SegurancaProperties seguranca;

    public CalculoMes(JdbcTemplate jdbc, SegurancaProperties seguranca) {
        this.jdbc = jdbc;
        this.seguranca = seguranca;
    }

    /** 1.º dia do mês, 00:00 em Luanda. */
    public static Instant inicio(YearMonth mes) {
        return mes.atDay(1).atStartOfDay(LUANDA).toInstant();
    }

    @Transactional(readOnly = true)
    public MesHistorico calcular(YearMonth mes, Instant agora) {
        Timestamp de = Timestamp.from(inicio(mes));
        Timestamp ate = Timestamp.from(inicio(mes.plusMonths(1)));

        int[] contas = jdbc.queryForObject("""
                select count(*) filter (where c.cat = 1), count(*) filter (where c.cat = 2), count(*) filter (where c.cat = 3)
                from (select case when bool_or(p.nome = 'ESTUDANTE') then 1
                                  when bool_or(p.nome in ('EMPRESA', 'SUPERVISOR')) then 2
                                  else 3 end as cat
                      from usuario u
                      left join usuario_papel up on up.usuario_id = u.id
                      left join papel p on p.id = up.papel_id
                      where u.criado_em >= ? and u.criado_em < ?
                      group by u.id) c
                """, (rs, i) -> new int[]{rs.getInt(1), rs.getInt(2), rs.getInt(3)}, de, ate);

        Object[] empresas = jdbc.queryForObject("""
                select count(*) filter (where criado_em >= ? and criado_em < ?),
                       count(*) filter (where aprovada_em >= ? and aprovada_em < ?),
                       coalesce(sum(extract(epoch from aprovada_em - criado_em) / 86400)
                                filter (where aprovada_em >= ? and aprovada_em < ?), 0)
                from empresa
                """, (rs, i) -> new Object[]{rs.getInt(1), rs.getInt(2), rs.getBigDecimal(3)}, de, ate, de, ate, de, ate);

        Integer entradas = null, falhas = null, bloqueios = null;
        if (!inicio(mes).isBefore(agora.minus(Duration.ofDays(seguranca.getRetencaoAcessosDias())))) {
            int[] a = jdbc.queryForObject("""
                    select count(*) filter (where evento = 'LOGIN_SUCESSO'),
                           count(*) filter (where evento in %s),
                           count(*) filter (where evento = 'BLOQUEIO_ATIVADO')
                    from registo_acesso where criado_em >= ? and criado_em < ?
                    """.formatted(PainelAdminService.FALHAS), (rs, i) -> new int[]{rs.getInt(1), rs.getInt(2), rs.getInt(3)}, de, ate);
            entradas = a[0];
            falhas = a[1];
            bloqueios = a[2];
        }

        Integer enviados = null, falhados = null;
        if (!inicio(mes).isBefore(agora.minus(LimpezaNotificacoesJob.RETENCAO_LIDAS))) {
            int[] e = jdbc.queryForObject("""
                    select count(*) filter (where email_estado = 'ENVIADO'), count(*) filter (where email_estado = 'FALHOU')
                    from notificacao where criada_em >= ? and criada_em < ?
                    """, (rs, i) -> new int[]{rs.getInt(1), rs.getInt(2)}, de, ate);
            enviados = e[0];
            falhados = e[1];
        }

        return new MesHistorico(mes, contas[0], contas[1], contas[2], (int) empresas[0], (int) empresas[1],
                ((BigDecimal) empresas[2]).setScale(2, RoundingMode.HALF_UP), entradas, falhas, bloqueios, enviados, falhados);
    }
}
