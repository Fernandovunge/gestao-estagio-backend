package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.documento.DocumentoPauta;
import com.insutec.gestao_estagios.relatorios.modelo.Ambito;

import com.insutec.gestao_estagios.relatorios.documento.ConversorPdf;
import com.insutec.gestao_estagios.relatorios.documento.Cores;
import com.insutec.gestao_estagios.relatorios.documento.Formatos;
import com.insutec.gestao_estagios.relatorios.documento.ModeloDocumento;
import com.insutec.gestao_estagios.relatorios.documento.Tabela;
import com.insutec.gestao_estagios.relatorios.documento.Tabela.Celula;
import com.insutec.gestao_estagios.relatorios.documento.Tabela.Coluna;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Declaração de Orientação (spec 2026-12-04, secção 4.2, C): documento oficial, só em PDF, com os estágios do ano letivo que
 * um orientador da instituição acompanhou, concluídos e com a avaliação fechada.
 */
@Component
public class DeclaracaoOrientacaoService {

    public static final String TITULO = "Declaração de Orientação";
    static final String CODIGO = "C";

    public record LinhaDeclaracao(String estudante, String curso, String entidade, LocalDate inicio, LocalDate fim, BigDecimal nota) {
    }

    /** {@code pdf}: o documento; {@code orientador}: o nome, para o nome do ficheiro. */
    public record Emitida(String orientador, byte[] pdf) {
    }

    private final JdbcTemplate jdbc;
    private final ConversorPdf conversor;

    public DeclaracaoOrientacaoService(JdbcTemplate jdbc, ConversorPdf conversor) {
        this.jdbc = jdbc;
        this.conversor = conversor;
    }

    @Transactional(readOnly = true)
    public Emitida emitir(long orientadorId, Ambito a) {
        String nome = orientador(orientadorId, a);
        return new Emitida(nome, conversor.converter(documento(nome, estagios(orientadorId, a), a)));
    }

    @Transactional(readOnly = true)
    String html(long orientadorId, Ambito a) {
        String nome = orientador(orientadorId, a);
        return documento(nome, estagios(orientadorId, a), a);
    }

    private String orientador(long orientadorId, Ambito a) {
        List<String> nomes = jdbc.queryForList("""
                select u.nome_completo from orientador o join usuario u on u.id = o.usuario_id
                where o.usuario_id = ? and u.instituicao_id = ?
                """, String.class, orientadorId, a.instituicaoId());
        if (nomes.isEmpty()) {
            throw new RecursoNaoEncontradoException("Orientador não encontrado.");
        }
        return nomes.getFirst();
    }

    private List<LinhaDeclaracao> estagios(long orientadorId, Ambito a) {
        List<LinhaDeclaracao> linhas = jdbc.query("""
                select u.nome_completo, c.nome as curso, emp.nome as entidade, coalesce(s.inicio_efetivo, s.data_inicio) as inicio,
                       s.data_fim, av.nota_final
                from estagio s
                join estudante e on e.usuario_id = s.estudante_id
                join usuario u on u.id = e.usuario_id
                join empresa emp on emp.id = s.empresa_id
                join avaliacao av on av.estagio_id = s.id
                left join curso c on c.id = e.curso_id
                where s.orientador_id = ? and e.instituicao_id = ? and s.confirmado_em >= ? and s.confirmado_em < ?
                  and s.estado = 'CONCLUIDO' and av.estado = 'FECHADA'
                order by u.nome_completo, s.confirmado_em
                """, (rs, i) -> new LinhaDeclaracao(rs.getString("nome_completo"),
                rs.getString("curso") == null ? RelatorioPautaService.SEM_CURSO : rs.getString("curso"), rs.getString("entidade"),
                rs.getDate("inicio").toLocalDate(), rs.getDate("data_fim") == null ? null : rs.getDate("data_fim").toLocalDate(),
                rs.getBigDecimal("nota_final")), orientadorId, a.instituicaoId(), a.de(), a.ate());
        if (linhas.isEmpty()) {
            throw new RegraNegocioException("Este orientador não tem estágios concluídos e avaliados no ano letivo.");
        }
        return linhas;
    }

    private static String documento(String orientador, List<LinhaDeclaracao> linhas, Ambito a) {
        LocalDate hoje = Formatos.dia(a.emitidoEm());
        Tabela tabela = new Tabela(List.of(new Coluna("Estudante", false), new Coluna("Curso", false), new Coluna("Entidade", false),
                new Coluna("Período", false), new Coluna("Classificação", true)),
                linhas.stream().map(l -> List.of(Celula.de(l.estudante()), Celula.de(l.curso()), Celula.de(l.entidade()),
                        Celula.de(l.fim() == null ? Formatos.data(l.inicio()) : Formatos.periodo(l.inicio(), l.fim())),
                        Celula.de(l.nota() == null ? "—" : Formatos.umaCasa(l.nota()) + " valores"))).toList());
        return new ModeloDocumento(Cores.COORDENACAO, DocumentoPauta.AREA, a.referencia(CODIGO), TITULO,
                List.of(new String[]{"Orientador", orientador}, new String[]{"Ano letivo", a.anoDesignacao()},
                        new String[]{"Emitido em", Formatos.dataHora(a.emitidoEm())}),
                a.rodape())
                .texto("Declara-se, para os devidos efeitos, que " + orientador + " orientou, no ano letivo " + a.anoDesignacao()
                        + ", os seguintes estágios curriculares:")
                .tabela(null, tabela, null)
                .assinatura("Luanda, " + hoje.getDayOfMonth() + " de " + Formatos.mesLongo(hoje) + " de " + hoje.getYear() + ".",
                        "A Coordenação de Estágios")
                .html();
    }
}
