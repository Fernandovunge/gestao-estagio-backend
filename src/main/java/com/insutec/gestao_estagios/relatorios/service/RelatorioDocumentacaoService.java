package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;

import com.insutec.gestao_estagios.relatorios.service.RelatorioMapaService.LinhaMapa;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Os dados do Controlo de Documentação: os estudantes do mapa ({@link RelatorioMapaService}), com o estado de cada tipo de documento ativo
 * da instituição, do plano de atividades e do relatório final do estágio do ano.
 */
@Component
public class RelatorioDocumentacaoService {

    public static final String VALIDADO = "Validado";
    public static final String POR_VALIDAR = "Por validar";
    public static final String REJEITADO = "Rejeitado";
    public static final String EM_FALTA = "Em falta";
    public static final String NADA = "—";

    /** {@code documentos}: um estado por tipo, pela ordem de {@link Documentacao#tipos()}. */
    public record LinhaDocumentacao(String numero, String estudante, String curso, List<String> documentos, String plano,
                                    String relatorio) {
    }

    public record Documentacao(List<String> tipos, List<LinhaDocumentacao> linhas) {
    }

    private record Tipo(long id, String nome, boolean obrigatorio) {
    }

    private record Estagio(boolean concluido, boolean semAcompanhamento, boolean temPlano, boolean formalizado,
                           boolean relatorio, boolean devolvido) {
    }

    private final RelatorioMapaService mapa;
    private final JdbcTemplate jdbc;

    public RelatorioDocumentacaoService(RelatorioMapaService mapa, JdbcTemplate jdbc) {
        this.mapa = mapa;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Documentacao recolher(Ambito a) {
        List<LinhaMapa> alunos = mapa.recolher(a);
        List<Tipo> tipos = jdbc.query("select id, nome, obrigatorio from tipo_documento where instituicao_id = ? and ativo order by nome",
                (rs, i) -> new Tipo(rs.getLong("id"), rs.getString("nome"), rs.getBoolean("obrigatorio")), a.instituicaoId());
        Map<String, String> documentos = new HashMap<>();
        jdbc.query("""
                select d.estudante_id, d.tipo_documento_id, d.estado
                from documento_estudante d join estudante e on e.usuario_id = d.estudante_id
                where e.instituicao_id = ?
                """, rs -> {
            documentos.put(rs.getLong("estudante_id") + ":" + rs.getLong("tipo_documento_id"), rs.getString("estado"));
        }, a.instituicaoId());

        List<Long> ids = alunos.stream().map(LinhaMapa::estagioId).filter(Objects::nonNull).toList();
        Map<Long, Estagio> estagios = new HashMap<>();
        if (!ids.isEmpty()) {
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
        }

        List<LinhaDocumentacao> linhas = new ArrayList<>();
        for (LinhaMapa m : alunos) {
            List<String> estados = tipos.stream().map(t -> documento(documentos.get(m.estudanteId() + ":" + t.id()), t.obrigatorio())).toList();
            Estagio s = m.estagioId() == null ? null : estagios.get(m.estagioId());
            linhas.add(new LinhaDocumentacao(m.numero(), m.estudante(), m.curso(), estados, plano(s), relatorio(s)));
        }
        return new Documentacao(tipos.stream().map(Tipo::nome).toList(), linhas);
    }

    private static String documento(String estado, boolean obrigatorio) {
        if (estado == null) {
            return obrigatorio ? EM_FALTA : NADA;
        }
        return switch (estado) {
            case "VALIDADO" -> VALIDADO;
            case "REJEITADO" -> REJEITADO;
            default -> POR_VALIDAR;
        };
    }

    private static String plano(Estagio s) {
        if (s == null || s.semAcompanhamento()) {
            return NADA;
        }
        return s.formalizado() ? "Formalizado" : "Por formalizar";
    }

    private static String relatorio(Estagio s) {
        if (s == null || !s.concluido()) {
            return NADA;
        }
        if (s.devolvido()) {
            return "Devolvido";
        }
        return s.relatorio() ? "Entregue" : EM_FALTA;
    }
}
