package com.insutec.gestao_estagios.relatorios.coordenacao;

import com.insutec.gestao_estagios.relatorios.base.ConversorPdf;
import com.insutec.gestao_estagios.relatorios.base.Cores;
import com.insutec.gestao_estagios.relatorios.base.EscritorExcel;
import com.insutec.gestao_estagios.relatorios.base.ModeloDocumento;
import com.insutec.gestao_estagios.relatorios.base.Tabela;
import com.insutec.gestao_estagios.relatorios.base.Tabela.Celula;
import com.insutec.gestao_estagios.relatorios.base.Tabela.Coluna;
import com.insutec.gestao_estagios.relatorios.coordenacao.DadosEntidades.LinhaEntidade;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Entidades Acolhedoras (spec 2026-12-04, secção 4.2, N): vagas e estágios do ano por entidade. */
@Component
public class RelatorioEntidades implements RelatorioCoordenacao {

    private final DadosEntidades dados;
    private final ConversorPdf conversor;
    private final EscritorExcel excel;

    public RelatorioEntidades(DadosEntidades dados, ConversorPdf conversor, EscritorExcel excel) {
        this.dados = dados;
        this.conversor = conversor;
        this.excel = excel;
    }

    @Override
    public TipoRelatorioCoordenacao tipo() {
        return TipoRelatorioCoordenacao.ENTIDADES;
    }

    @Override
    public byte[] pdf(Ambito a) {
        return conversor.converter(html(a));
    }

    String html(Ambito a) {
        List<LinhaEntidade> linhas = dados.recolher(a);
        return new ModeloDocumento(Cores.COORDENACAO, RelatorioPauta.AREA, a.referencia(tipo()), tipo().titulo(), a.identificacao(),
                a.rodape())
                .paragrafo("1. Síntese", sintese(a, linhas))
                .tabela("2. Por entidade", tabela(linhas), "Vagas: as publicadas no ano letivo para os cursos da instituição ou sem "
                        + "cursos-alvo. As entidades externas (registadas com um estágio externo) não publicam vagas.")
                .html();
    }

    @Override
    public byte[] xlsx(Ambito a) {
        return excel.escrever(List.of(new EscritorExcel.Folha("Por entidade", tipo().titulo(), a.identificacao(),
                tabela(dados.recolher(a)))), Cores.COORDENACAO);
    }

    private static LinhaEntidade total(List<LinhaEntidade> linhas) {
        return new LinhaEntidade("Total", "",
                linhas.stream().map(LinhaEntidade::vagas).filter(Objects::nonNull).mapToInt(Integer::intValue).sum(),
                linhas.stream().map(LinhaEntidade::lugares).filter(Objects::nonNull).mapToInt(Integer::intValue).sum(),
                linhas.stream().mapToInt(LinhaEntidade::estagios).sum(), linhas.stream().mapToInt(LinhaEntidade::emCurso).sum(),
                linhas.stream().mapToInt(LinhaEntidade::concluidos).sum());
    }

    static String sintese(Ambito a, List<LinhaEntidade> linhas) {
        if (linhas.isEmpty()) {
            return "No ano letivo " + a.anoDesignacao() + " ainda não há entidades com vagas publicadas ou estágios.";
        }
        LinhaEntidade t = total(linhas);
        int n = linhas.size();
        StringBuilder s = new StringBuilder("No ano letivo ").append(a.anoDesignacao()).append(", ")
                .append(n == 1 ? "1 entidade publicou vagas ou acolheu" : n + " entidades publicaram vagas ou acolheram")
                .append(" estagiários: ").append(contar(t.vagas(), "vaga publicada", "vagas publicadas"))
                .append(", com ").append(contar(t.lugares(), "lugar", "lugares"))
                .append(", e ").append(contar(t.estagios(), "estágio", "estágios"));
        if (t.estagios() == 1) {
            s.append(t.concluidos() == 1 ? ", já concluído" : ", ainda por concluir");
        } else if (t.estagios() > 1) {
            s.append(", ").append(t.concluidos()).append(t.concluidos() == 1 ? " dos quais concluído" : " dos quais concluídos");
        }
        return s.append('.').toString();
    }

    private static String contar(int n, String um, String varios) {
        return n + " " + (n == 1 ? um : varios);
    }

    private static Tabela tabela(List<LinhaEntidade> linhas) {
        List<List<Celula>> corpo = new ArrayList<>();
        linhas.forEach(l -> corpo.add(celulas(l)));
        if (!linhas.isEmpty()) {
            corpo.add(celulas(total(linhas)));
        }
        return new Tabela(List.of(new Coluna("Entidade", false), new Coluna("Setor", false), new Coluna("Vagas publicadas", true),
                new Coluna("Lugares oferecidos", true), new Coluna("Estágios do ano", true), new Coluna("Em curso", true),
                new Coluna("Concluídos", true)), corpo);
    }

    private static List<Celula> celulas(LinhaEntidade l) {
        return List.of(Celula.de(l.entidade()), Celula.de(l.setor() == null ? "—" : l.setor()),
                Celula.de(l.vagas() == null ? "—" : String.valueOf(l.vagas())), Celula.de(l.lugares() == null ? "—" : String.valueOf(l.lugares())),
                Celula.de(String.valueOf(l.estagios())), Celula.de(String.valueOf(l.emCurso())), Celula.de(String.valueOf(l.concluidos())));
    }
}
