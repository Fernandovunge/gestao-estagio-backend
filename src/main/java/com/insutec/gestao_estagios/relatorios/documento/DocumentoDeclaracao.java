package com.insutec.gestao_estagios.relatorios.documento;

import com.insutec.gestao_estagios.relatorios.documento.Tabela.Celula;
import com.insutec.gestao_estagios.relatorios.documento.Tabela.Coluna;
import com.insutec.gestao_estagios.relatorios.modelo.Ambito;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** O HTML da Declaração de Orientação (texto, tabela dos estágios e assinatura da coordenação). */
public final class DocumentoDeclaracao {

    public static final String TITULO = "Declaração de Orientação";
    static final String CODIGO = "C";

    /** {@code fim} e {@code nota} podem ser nulos. */
    public record LinhaDeclaracao(String estudante, String curso, String entidade, LocalDate inicio, LocalDate fim, BigDecimal nota) {
    }

    private DocumentoDeclaracao() {
    }

    public static String html(String orientador, List<LinhaDeclaracao> linhas, Ambito a) {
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
