package com.insutec.gestao_estagios.relatorios.documento;

import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa;
import com.insutec.gestao_estagios.relatorios.service.RelatorioEmpresaService;

import com.insutec.gestao_estagios.relatorios.documento.Tabela.Celula;
import com.insutec.gestao_estagios.relatorios.documento.Tabela.Coluna;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa.LinhaEstagio;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa.Sintese;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;

/** O "Relatório de Acompanhamento de Estágios" da empresa em PDF e Excel (spec 2026-12-04, secções 3 e 4.1). */
@Component
public class DocumentoEmpresa {

    static final String TITULO = "Relatório de Acompanhamento de Estágios";
    static final String RODAPE = "Documento emitido automaticamente pelo Sistema de Gestão de Estágios do INSUTEC. "
            + "Uso reservado à entidade destinatária.";
    /** No email (resumido), acima disto a tabela de estágios mostra só os que têm observação. */
    static final int MAXIMO_RESUMIDO = 8;

    private final ConversorPdf conversor;
    private final EscritorExcel excel;

    public DocumentoEmpresa(ConversorPdf conversor, EscritorExcel excel) {
        this.conversor = conversor;
        this.excel = excel;
    }

    public byte[] pdf(RelatorioEmpresa r, boolean resumido) {
        return conversor.converter(html(r, resumido));
    }

    public String html(RelatorioEmpresa r, boolean resumido) {
        ModeloDocumento m = new ModeloDocumento(Cores.EMPRESA, "Sistema de Gestão de Estágios", referencia(r), TITULO,
                identificacao(r), RODAPE);
        int n = 1;
        m.paragrafo(n++ + ". Síntese do período", sintese(r, 2));
        if (!r.pendencias().isEmpty()) {
            m.tabela(n + ". Assuntos pendentes de decisão", pendencias(r, n),
                    "Assuntos em aberto à data de emissão; a antiguidade e os prazos contam até esse dia.");
            n++;
        }
        if (!r.estagios().isEmpty()) {
            List<LinhaEstagio> linhas = r.estagios();
            String nota = null;
            if (resumido && linhas.size() > MAXIMO_RESUMIDO) {
                List<LinhaEstagio> com = linhas.stream().filter(l -> !"—".equals(l.observacao())).toList();
                int resto = linhas.size() - com.size();
                linhas = com;
                nota = resto == 0 ? null : "E mais " + resto + (resto == 1 ? " estágio sem observações." : " estágios sem observações.");
            }
            m.titulo(n++ + ". Estagiários por área de estágio");
            Map<String, List<LinhaEstagio>> porArea = porArea(r.estagios());
            Map<String, List<LinhaEstagio>> mostrar = porArea(linhas);
            List<String> areas = new ArrayList<>(mostrar.keySet());
            for (int i = 0; i < areas.size(); i++) {
                String area = areas.get(i);
                int total = porArea.get(area).size();
                m.subtitulo(area + " — " + total + (total == 1 ? " estagiário" : " estagiários"));
                m.tabela(null, estagios(mostrar.get(area), false), i == areas.size() - 1 ? nota : null, LARGURAS_ESTAGIOS);
            }
            if (areas.isEmpty() && nota != null) {
                m.texto(nota);
            }
        }
        m.tabela(n++ + ". Movimento de estágios e recrutamento", movimento(r), null);
        if (!r.vagas().isEmpty()) {
            m.tabela(n + ". Situação das vagas abertas", vagas(r), null);
        }
        return m.html();
    }

    public byte[] xlsx(RelatorioEmpresa r) {
        List<String[]> id = identificacao(r);
        return excel.escrever(List.of(
                new EscritorExcel.Folha("Pendentes", "Assuntos pendentes de decisão", id, pendencias(r, 1)),
                new EscritorExcel.Folha("Estágios", "Estagiários por área de estágio", id, estagios(r.estagios(), true)),
                new EscritorExcel.Folha("Movimento", "Movimento de estágios e recrutamento", id, movimento(r)),
                new EscritorExcel.Folha("Vagas", "Situação das vagas abertas", id, vagas(r))));
    }

    /** Relatorio_Kianda_Tech_Lda_2026-11-23_2026-11-29.pdf (sem acentos nem pontuação). */
    public static String nomeFicheiro(RelatorioEmpresa r, String extensao) {
        return "Relatorio_" + saneado(r.nomeEmpresa()) + "_" + r.de() + "_" + r.ate() + "." + extensao;
    }

    /** O nome da empresa só com letras e algarismos sem acentos, separados por "_" (para nomes de ficheiros). */
    public static String saneado(String nome) {
        return java.text.Normalizer.normalize(nome, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replaceAll("[^A-Za-z0-9]+", "_").replaceAll("^_+|_+$", "");
    }

    static String referencia(RelatorioEmpresa r) {
        return String.format("RS-%04d-%d-%02d", r.empresaId(), r.ate().get(IsoFields.WEEK_BASED_YEAR),
                r.ate().get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
    }

    private static List<String[]> identificacao(RelatorioEmpresa r) {
        String entidade = r.nif() == null || r.nif().isBlank() ? r.nomeEmpresa() : r.nomeEmpresa() + " — NIF " + r.nif();
        return List.of(new String[]{"Entidade acolhedora", entidade}, new String[]{"Período", Formatos.periodo(r.de(), r.ate())},
                new String[]{"Destinatário", "Responsável pelos estágios"}, new String[]{"Emitido em", Formatos.dataHora(r.emitidoEm())});
    }

    // --- Síntese ----------------------------------------------------------------------------------------------

    static String sintese(RelatorioEmpresa r, int secaoPendencias) {
        Sintese s = r.sintese();
        boolean semMovimento = r.movimento().stream().allMatch(m -> m.periodo().equals("0") || m.periodo().equals("0 / 0"));
        if (s.emCurso() == 0 && s.pendencias() == 0 && r.vagas().isEmpty() && semMovimento) {
            return "No período em referência não houve atividade de estágios nem de recrutamento a registar.";
        }
        StringBuilder t = new StringBuilder("No período em referência ");
        t.append(s.emCurso() == 0 ? "a entidade não teve estágios em curso."
                : "a entidade manteve " + extenso(s.emCurso()) + (s.emCurso() == 1 ? " estágio em curso." : " estágios em curso."));
        t.append(areas(r));
        List<String> partes = new ArrayList<>();
        boolean nome = false;
        if (s.iniciados() > 0) {
            partes.add((s.iniciados() == 1 ? "iniciou-se " : "iniciaram-se ") + extenso(s.iniciados())
                    + (s.iniciados() == 1 ? " estágio" : " estágios"));
            nome = true;
        }
        if (s.concluidos() > 0) {
            partes.add((s.concluidos() == 1 ? "concluiu-se " : "concluíram-se ") + extenso(s.concluidos())
                    + (nome ? "" : s.concluidos() == 1 ? " estágio" : " estágios"));
            nome = true;
        }
        if (s.interrompidos() > 0) {
            partes.add((s.interrompidos() == 1 ? "foi interrompido " : "foram interrompidos ") + extenso(s.interrompidos())
                    + (nome ? "" : s.interrompidos() == 1 ? " estágio" : " estágios"));
        }
        if (!partes.isEmpty()) {
            String frase = partes.size() == 1 ? partes.get(0)
                    : String.join(", ", partes.subList(0, partes.size() - 1)) + " e " + partes.get(partes.size() - 1);
            t.append(' ').append(Character.toUpperCase(frase.charAt(0))).append(frase.substring(1)).append('.');
        }
        if (s.pendencias() > 0) {
            t.append(' ');
            if (s.pendencias() == 1) {
                t.append("Encontra-se um assunto pendente de decisão");
                t.append(s.pendenciasProximas() > 0 ? ", com prazo nos próximos sete dias" : "");
                t.append(", descrito no ponto ").append(secaoPendencias).append('.');
            } else {
                t.append("Encontram-se ").append(extenso(s.pendencias())).append(" assuntos pendentes de decisão");
                if (s.pendenciasProximas() > 0) {
                    t.append(", dos quais ").append(extenso(s.pendenciasProximas())).append(" com prazo nos próximos sete dias");
                }
                t.append(", descritos no ponto ").append(secaoPendencias).append('.');
            }
        }
        return t.toString();
    }

    /**
     * As áreas dos estagiários do período (os da secção 3), com quantos tem cada uma: " Os estagiários do período
     * distribuem-se por 2 áreas: A (2) e B (1)."; vazio sem estagiários.
     */
    static String areas(RelatorioEmpresa r) {
        Map<String, List<LinhaEstagio>> porArea = porArea(r.estagios());
        int total = r.estagios().size();
        if (total == 0) {
            return "";
        }
        if (porArea.size() == 1) {
            String area = porArea.keySet().iterator().next();
            String de = RelatorioEmpresaService.SEM_AREA.equals(area) ? " não tem área indicada." : " é da área de " + area + ".";
            String dos = RelatorioEmpresaService.SEM_AREA.equals(area) ? " não têm área indicada." : " são da área de " + area + ".";
            return total == 1 ? " O estagiário do período" + de : " Os " + total + " estagiários do período" + dos;
        }
        List<String> partes = porArea.entrySet().stream()
                .map(e -> (RelatorioEmpresaService.SEM_AREA.equals(e.getKey()) ? "sem área indicada" : e.getKey()) + " (" + e.getValue().size() + ")")
                .toList();
        return " Os estagiários do período distribuem-se por " + porArea.size() + " áreas: "
                + String.join(", ", partes.subList(0, partes.size() - 1)) + " e " + partes.getLast() + ".";
    }

    static String extenso(int n) {
        return Formatos.extenso(n);
    }

    // --- Tabelas ----------------------------------------------------------------------------------------------

    private static Tabela pendencias(RelatorioEmpresa r, int secao) {
        List<List<Celula>> linhas = new ArrayList<>();
        int i = 1;
        for (RelatorioEmpresa.Pendencia p : r.pendencias()) {
            linhas.add(List.of(Celula.de(secao + "." + i++), Celula.de(p.assunto()), Celula.de(p.referencia()), Celula.de(p.prazo()),
                    p.alta() ? Celula.alerta("Alta") : Celula.de("Média")));
        }
        return new Tabela(List.of(new Coluna("N.º", false), new Coluna("Assunto", false), new Coluna("Referência", false),
                new Coluna("Prazo / antiguidade", false), new Coluna("Prioridade", false)), linhas);
    }

    /** Iguais em todas as áreas, para as tabelas ficarem alinhadas. */
    private static final int[] LARGURAS_ESTAGIOS = {13, 23, 11, 14, 10, 9, 20};

    /** Por área, pela ordem em que vêm (o serviço já as ordena). */
    static Map<String, List<LinhaEstagio>> porArea(List<LinhaEstagio> linhas) {
        Map<String, List<LinhaEstagio>> m = new LinkedHashMap<>();
        linhas.forEach(l -> m.computeIfAbsent(l.area(), k -> new ArrayList<>()).add(l));
        return m;
    }

    /** {@code comArea}: no Excel a área vai em cada linha (para filtrar); no PDF é o título do grupo. */
    private static Tabela estagios(List<LinhaEstagio> estagios, boolean comArea) {
        List<List<Celula>> linhas = new ArrayList<>();
        for (LinhaEstagio e : estagios) {
            String assid = e.assiduidade() == null ? "—" : Math.round(e.assiduidade()) + " %";
            boolean assidBaixa = e.assiduidade() != null && e.assiduidade() < RelatorioEmpresaService.ASSIDUIDADE_MINIMA;
            List<Celula> l = new ArrayList<>();
            if (comArea) l.add(Celula.de(e.area()));
            l.addAll(List.of(Celula.de(e.estagiario()), Celula.de(e.estagio()), Celula.de(e.supervisor()), Celula.de(periodo(e)),
                    Celula.de(e.estado()), assidBaixa ? Celula.alerta(assid) : Celula.de(assid), Celula.de(e.observacao())));
            linhas.add(l);
        }
        List<Coluna> colunas = new ArrayList<>();
        if (comArea) colunas.add(new Coluna("Área", false));
        colunas.addAll(List.of(new Coluna("Estagiário", false), new Coluna("Estágio / departamento", false), new Coluna("Supervisor", false),
                new Coluna("Período", false), new Coluna("Estado", false), new Coluna("Assiduidade", true), new Coluna("Observação", false)));
        return new Tabela(colunas, linhas);
    }

    private static String periodo(LinhaEstagio e) {
        if (e.inicio() == null) return "—";
        return e.fim() == null ? "Desde " + Formatos.data(e.inicio()) : Formatos.periodo(e.inicio(), e.fim());
    }

    private static Tabela movimento(RelatorioEmpresa r) {
        String[] nomes = nomesPeriodos(r.de(), r.ate());
        List<List<Celula>> linhas = r.movimento().stream()
                .map(m -> List.of(Celula.de(m.indicador()), Celula.de(m.periodo()), Celula.de(m.anterior()), Celula.de(m.anoLetivo())))
                .toList();
        return new Tabela(List.of(new Coluna("Indicador", false), new Coluna(nomes[0], true), new Coluna(nomes[1], true),
                new Coluna("Acumulado do ano letivo", true)), linhas);
    }

    /** "Semana 48"/"Semana 47" para uma semana de segunda a domingo; "Novembro"/"Outubro" para um mês inteiro. */
    static String[] nomesPeriodos(LocalDate de, LocalDate ate) {
        if (de.getDayOfWeek() == DayOfWeek.MONDAY && ate.equals(de.plusDays(6))) {
            return new String[]{"Semana " + ate.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR),
                    "Semana " + ate.minusWeeks(1).get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)};
        }
        if (de.getDayOfMonth() == 1 && ate.equals(de.withDayOfMonth(de.lengthOfMonth()))) {
            return new String[]{maiuscula(Formatos.mesLongo(de)), maiuscula(Formatos.mesLongo(de.minusMonths(1)))};
        }
        return new String[]{"Período", "Período anterior"};
    }

    private static String maiuscula(String s) {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static Tabela vagas(RelatorioEmpresa r) {
        List<List<Celula>> linhas = r.vagas().stream()
                .map(v -> List.of(Celula.de(v.titulo()), Celula.de(v.area()), Celula.de(String.valueOf(v.candidaturas())), Celula.de(String.valueOf(v.entrevistas())),
                        Celula.de(String.valueOf(v.ofertas())), Celula.de(String.valueOf(v.aceitacoes())),
                        Celula.de(String.valueOf(v.lugaresPorPreencher()))))
                .toList();
        return new Tabela(List.of(new Coluna("Vaga", false), new Coluna("Área", false), new Coluna("Candidaturas", true), new Coluna("Entrevistas", true),
                new Coluna("Ofertas", true), new Coluna("Aceitações", true), new Coluna("Lugares por preencher", true)), linhas);
    }
}
