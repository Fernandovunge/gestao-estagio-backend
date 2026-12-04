package com.insutec.gestao_estagios.relatorios.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** As consultas do Controlo de Documentação. */
@Repository
public class RelatorioDocumentacaoRepository {

    public record Tipo(long id, String nome, boolean obrigatorio) {
    }

    /** {@code relatorio}: há relatório final; {@code devolvido}: foi devolvido. */
    public record Estagio(boolean concluido, boolean semAcompanhamento, boolean temPlano, boolean formalizado,
                          boolean relatorio, boolean devolvido) {
    }

    private final JdbcTemplate jdbc;

    public RelatorioDocumentacaoRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Os tipos de documento ativos da instituição, por nome. */
    public List<Tipo> tiposAtivos(long instituicaoId) {
        return jdbc.query("select id, nome, obrigatorio from tipo_documento where instituicao_id = ? and ativo order by nome",
                (rs, i) -> new Tipo(rs.getLong("id"), rs.getString("nome"), rs.getBoolean("obrigatorio")), instituicaoId);
    }

    /** O estado de cada documento dos estudantes da instituição, pela chave {@link #chave(long, long)}. */
    public Map<String, String> documentos(long instituicaoId) {
        Map<String, String> documentos = new HashMap<>();
        jdbc.query("""
                select d.estudante_id, d.tipo_documento_id, d.estado
                from documento_estudante d join estudante e on e.usuario_id = d.estudante_id
                where e.instituicao_id = ?
                """, rs -> {
            documentos.put(chave(rs.getLong("estudante_id"), rs.getLong("tipo_documento_id")), rs.getString("estado"));
        }, instituicaoId);
        return documentos;
    }

    public static String chave(long estudanteId, long tipoId) {
        return estudanteId + ":" + tipoId;
    }

    /** O plano de atividades e o relatório final destes estágios, por id. */
    public Map<Long, Estagio> estagios(Collection<Long> ids) {
        Map<Long, Estagio> estagios = new HashMap<>();
        if (ids.isEmpty()) {
            return estagios;
        }
        jdbc.query("""
                select s.id, s.estado = 'CONCLUIDO' as concluido, s.sem_acompanhamento, pe.estagio_id is not null as tem_plano,
                       pe.formalizado_em is not null as formalizado, r.id is not null as relatorio, r.devolvido_em is not null as devolvido
                from estagio s
                left join plano_estagio pe on pe.estagio_id = s.id
                left join avaliacao av on av.estagio_id = s.id
                left join relatorio_estagio r on r.avaliacao_id = av.id and r.tipo = 'FINAL'
                where s.id in (%s)
                """.formatted(ids.stream().map(String::valueOf).collect(Collectors.joining(","))), rs -> {
            estagios.put(rs.getLong("id"), new Estagio(rs.getBoolean("concluido"), rs.getBoolean("sem_acompanhamento"),
                    rs.getBoolean("tem_plano"), rs.getBoolean("formalizado"), rs.getBoolean("relatorio"), rs.getBoolean("devolvido")));
        });
        return estagios;
    }
}
