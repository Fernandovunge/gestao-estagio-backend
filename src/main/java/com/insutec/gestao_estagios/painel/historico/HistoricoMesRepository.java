package com.insutec.gestao_estagios.painel.historico;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

/** Linhas de {@code historico_mes}: gravadas uma vez, nunca reescritas. */
@Repository
public class HistoricoMesRepository {

    private static final RowMapper<MesHistorico> LINHA = (rs, i) -> new MesHistorico(
            YearMonth.from(rs.getDate("mes").toLocalDate()),
            rs.getInt("contas_estudantes"), rs.getInt("contas_empresas"), rs.getInt("contas_outras"),
            rs.getInt("empresas_registadas"), rs.getInt("empresas_aprovadas"), rs.getBigDecimal("dias_aprovacao_soma"),
            rs.getObject("entradas", Integer.class), rs.getObject("falhas_login", Integer.class),
            rs.getObject("bloqueios", Integer.class), rs.getObject("emails_enviados", Integer.class),
            rs.getObject("emails_falhados", Integer.class));

    private final JdbcTemplate jdbc;

    public HistoricoMesRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Grava o mês se ainda não existir; devolve se inseriu. */
    public boolean gravar(MesHistorico m, Instant agora) {
        return jdbc.update("""
                insert into historico_mes (mes, contas_estudantes, contas_empresas, contas_outras, empresas_registadas,
                                           empresas_aprovadas, dias_aprovacao_soma, entradas, falhas_login, bloqueios,
                                           emails_enviados, emails_falhados, guardado_em)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                on conflict (mes) do nothing
                """, Date.valueOf(m.mes().atDay(1)), m.contasEstudantes(), m.contasEmpresas(), m.contasOutras(),
                m.empresasRegistadas(), m.empresasAprovadas(), m.diasAprovacaoSoma(), m.entradas(), m.falhasLogin(),
                m.bloqueios(), m.emailsEnviados(), m.emailsFalhados(), Timestamp.from(agora)) == 1;
    }

    /** Meses guardados de {@code de} a {@code ate} (inclusive), por ordem. */
    public List<MesHistorico> entre(YearMonth de, YearMonth ate) {
        return jdbc.query("select * from historico_mes where mes >= ? and mes <= ? order by mes", LINHA,
                Date.valueOf(de.atDay(1)), Date.valueOf(ate.atDay(1)));
    }

    /** O primeiro mês guardado com acessos e emails completos. */
    public Optional<YearMonth> primeiroCompleto() {
        return jdbc.query("""
                select min(mes) from historico_mes where entradas is not null and emails_enviados is not null
                """, (rs, i) -> rs.getDate(1)).stream().filter(d -> d != null).findFirst()
                .map(d -> YearMonth.from(d.toLocalDate()));
    }
}
