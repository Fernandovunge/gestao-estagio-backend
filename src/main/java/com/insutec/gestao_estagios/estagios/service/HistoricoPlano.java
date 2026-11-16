package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.dto.PlanoEstagioResponse;
import com.insutec.gestao_estagios.estagios.dto.Ref;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

/** Histórico do plano de um estágio (spec 2026-11-16 §7): aplicação, formalização e alterações justificadas. */
@Component
public class HistoricoPlano {

    private final JdbcTemplate jdbc;
    private final Clock relogio;

    public HistoricoPlano(JdbcTemplate jdbc, Clock relogio) {
        this.jdbc = jdbc;
        this.relogio = relogio;
    }

    public void registar(Long estagioId, String evento, Usuario autor, String detalhe) {
        jdbc.update("insert into plano_estagio_historico (estagio_id, evento, autor_id, detalhe, criado_em) values (?, ?, ?, ?, ?)",
                estagioId, evento, autor == null ? null : autor.getId(),
                detalhe == null ? null : detalhe.length() > 2000 ? detalhe.substring(0, 2000) : detalhe,
                Timestamp.from(Instant.now(relogio)));
    }

    public List<PlanoEstagioResponse.Historico> listar(Long estagioId) {
        return jdbc.query("""
                select h.evento, h.detalhe, h.criado_em, u.id as autor_id, u.nome_completo
                from plano_estagio_historico h left join usuario u on u.id = h.autor_id
                where h.estagio_id = ? order by h.criado_em desc, h.id desc""",
                (rs, n) -> new PlanoEstagioResponse.Historico(rs.getString("evento"),
                        rs.getObject("autor_id") == null ? null : new Ref(rs.getLong("autor_id"), rs.getString("nome_completo")),
                        rs.getString("detalhe"), rs.getTimestamp("criado_em").toInstant()), estagioId);
    }
}
