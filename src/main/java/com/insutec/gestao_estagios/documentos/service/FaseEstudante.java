package com.insutec.gestao_estagios.documentos.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Fase do estudante para os documentos, pelos seus estágios: em preparação > em curso > concluído > sem estágio.
 * Um estágio interrompido não conta (o estudante pode voltar a candidatar-se).
 */
@Component
public class FaseEstudante {

    public enum Fase { SEM_ESTAGIO, PREPARACAO, CURSO, CONCLUIDO }

    /** Expressão SQL com a fase do estudante {@code e} (alias da tabela {@code estudante}); devolve o nome da {@link Fase}. */
    public static final String SQL_FASE = """
            (case
               when exists (select 1 from estagio s where s.estudante_id = e.usuario_id and s.estado = 'EM_PREPARACAO') then 'PREPARACAO'
               when exists (select 1 from estagio s where s.estudante_id = e.usuario_id and s.estado = 'EM_CURSO') then 'CURSO'
               when exists (select 1 from estagio s where s.estudante_id = e.usuario_id and s.estado = 'CONCLUIDO') then 'CONCLUIDO'
               else 'SEM_ESTAGIO' end)""";

    private final JdbcTemplate jdbc;

    public FaseEstudante(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Fase de(Long estudanteId) {
        String fase = jdbc.queryForObject("select " + SQL_FASE + " from estudante e where e.usuario_id = ?", String.class, estudanteId);
        return Fase.valueOf(fase);
    }
}
