package com.insutec.gestao_estagios.ia.compatibilidade;

import com.insutec.gestao_estagios.estudantes.entity.Disponibilidade;
import com.insutec.gestao_estagios.ia.IaProperties;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.AbaixoDoNivel;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.CodigoCriterio;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.CompatibilidadeResponse;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.CriterioResponse;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.DetalheCompetencias;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.EstadoCompatibilidade;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.Formula;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.GrupoCompetencias;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.SemanticaResponse;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.Sugestao;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A compatibilidade segundo a monografia (2.5): fase 1 elegibilidade ({@link Elegibilidade}), fase 2
 * P = Σ wᵢ × Cᵢ com os critérios CC01–CC05 (Tabela 8) e fase 3 S (semelhança semântica); Score = α × P + (1 − α) × S.
 * Cada parte vem explicada e o estudante recebe sugestões. Sem acesso à base (os dados chegam já carregados).
 */
@Component
public class CalculadoraCompatibilidade {

    private static final String SO_SE_FOR_VERDADE = " Só se for verdade.";

    private final IaProperties propriedades;
    private final ComparadorLocalizacao localizacoes;

    public CalculadoraCompatibilidade(IaProperties propriedades) {
        this.propriedades = propriedades;
        this.localizacoes = new ComparadorLocalizacao(propriedades.getLocalizacaoIgnorar());
    }

    /** Pesos wᵢ da configuração, por critério. */
    public Map<CodigoCriterio, Integer> pesos() {
        IaProperties.Criterios c = propriedades.getCriterios();
        Map<CodigoCriterio, Integer> m = new EnumMap<>(CodigoCriterio.class);
        m.put(CodigoCriterio.CC01, c.getArea());
        m.put(CodigoCriterio.CC02, c.getCompetencias());
        m.put(CodigoCriterio.CC03, c.getNivel());
        m.put(CodigoCriterio.CC04, c.getInteresses());
        m.put(CodigoCriterio.CC05, c.getLocalizacao());
        return m;
    }

    /**
     * P = Σ wᵢ × Cᵢ com os pesos fixos da Tabela 8 (somam 100); Score = α × P + (1 − α) × S. O que falta conta 0:
     * um critério sem valor e S sem texto do estudante (decisão de 2026-12-10, «mais realista»).
     */
    static Formula combinar(Map<CodigoCriterio, Integer> valores, Integer s, Map<CodigoCriterio, Integer> pesos,
                            double alfa) {
        double soma = 0;
        int somaPesos = 0;
        for (Map.Entry<CodigoCriterio, Integer> e : pesos.entrySet()) {
            Integer c = valores.get(e.getKey());
            soma += (double) e.getValue() * (c == null ? 0 : c);
            somaPesos += e.getValue();
        }
        double p = somaPesos == 0 ? 0 : soma / somaPesos;
        double sd = s == null ? 0 : s;
        return new Formula(alfa, p, sd, alfa * p + (1 - alfa) * sd);
    }

    public CompatibilidadeResponse calcular(DadosCompatibilidade d, Leitor leitor) {
        Elegibilidade.Resultado elegibilidade = Elegibilidade.avaliar(d, leitor);
        List<Parcial> parciais = criterios(d, leitor);
        SemanticaResponse semantica = semantica(d, leitor);
        Map<CodigoCriterio, Integer> pesos = pesos();
        Formula formula = formula(parciais, semantica, pesos);

        int somaPesos = pesos.values().stream().mapToInt(Integer::intValue).sum();
        List<CriterioResponse> criterios = parciais.stream().map(p -> {
            int peso = pesos.get(p.codigo());
            double efetivo = somaPesos == 0 ? 0 : peso * 100.0 / somaPesos;
            if (!p.avaliado()) {
                return new CriterioResponse(p.codigo(), nome(p.codigo()), peso, efetivo, false, 0, 0.0,
                        "Conta 0 porque " + p.texto(), null);
            }
            return new CriterioResponse(p.codigo(), nome(p.codigo()), peso, efetivo, true, p.valor(),
                    efetivo * p.valor() / 100.0, p.texto(), p.detalhe());
        }).toList();

        if (!elegibilidade.elegivel()) {
            return new CompatibilidadeResponse(EstadoCompatibilidade.CALCULADA, null, false, elegibilidade.motivos(),
                    null, criterios, semantica, List.of(), Instant.now(), null);
        }
        Double exato = formula.score();
        List<Sugestao> sugestoes = leitor == Leitor.ESTUDANTE ? sugestoes(d, exato, semantica) : List.of();
        return new CompatibilidadeResponse(EstadoCompatibilidade.CALCULADA,
                exato == null ? null : (int) Math.round(exato), true, List.of(), formula, criterios, semantica,
                sugestoes, Instant.now(), exato);
    }

    /** Cosseno → percentagem: semelhancaMinima vale 0 %, semelhancaMaxima vale 100 %. */
    int reescalar(double cosseno) {
        double min = propriedades.getSemelhancaMinima();
        double max = propriedades.getSemelhancaMaxima();
        double fracao = Math.clamp((cosseno - min) / (max - min), 0.0, 1.0);
        return (int) Math.round(fracao * 100);
    }

    /** Um critério antes dos pesos: avaliado com valor e explicação, ou não avaliado com a razão (fim de frase). */
    private record Parcial(CodigoCriterio codigo, boolean avaliado, Integer valor, String texto,
                           DetalheCompetencias detalhe) {
        static Parcial com(CodigoCriterio codigo, int valor, String explicacao) {
            return new Parcial(codigo, true, valor, explicacao, null);
        }

        static Parcial sem(CodigoCriterio codigo, String razao) {
            return new Parcial(codigo, false, null, razao, null);
        }
    }

    private Formula formula(List<Parcial> parciais, SemanticaResponse semantica, Map<CodigoCriterio, Integer> pesos) {
        Map<CodigoCriterio, Integer> valores = new EnumMap<>(CodigoCriterio.class);
        parciais.stream().filter(Parcial::avaliado).forEach(p -> valores.put(p.codigo(), p.valor()));
        return combinar(valores, semantica.avaliada() ? semantica.valor() : null, pesos, propriedades.getAlfa());
    }

    /** Score exato (sem explicações), para medir o ganho de uma sugestão. */
    private Double score(DadosCompatibilidade d) {
        return formula(criterios(d, Leitor.ESTUDANTE), semantica(d, Leitor.ESTUDANTE), pesos()).score();
    }

    private static String nome(CodigoCriterio codigo) {
        return switch (codigo) {
            case CC01 -> "Área de formação";
            case CC02 -> "Competências técnicas";
            case CC03 -> "Nível académico";
            case CC04 -> "Interesses profissionais";
            case CC05 -> "Localização e modalidade";
        };
    }

    private List<Parcial> criterios(DadosCompatibilidade d, Leitor leitor) {
        boolean e = leitor == Leitor.ESTUDANTE;
        return List.of(area(d, e), competencias(d), nivel(d, e), interesses(d, e), localizacao(d, e));
    }

    // ---- CC01 Área de formação ----

    private Parcial area(DadosCompatibilidade d, boolean e) {
        if (d.cursoId() == null) {
            return Parcial.com(CodigoCriterio.CC01, 0,
                    e ? "Não indicou o seu curso no perfil." : "O estudante não indicou o curso.");
        }
        if (d.cursosAlvo() != null && d.cursosAlvo().contains(d.cursoId())) {
            return Parcial.com(CodigoCriterio.CC01, 100,
                    "O curso " + d.cursoNome() + " está entre os cursos indicados pela empresa.");
        }
        if (d.semelhancaCursoArea() == null) {
            return Parcial.sem(CodigoCriterio.CC01, "ainda não há dados para comparar o curso com a área da vaga.");
        }
        int p = reescalar(d.semelhancaCursoArea());
        return Parcial.com(CodigoCriterio.CC01, p,
                "O curso " + d.cursoNome() + " comparado com a área " + d.areaFormacao() + ": " + p + " %.");
    }

    // ---- CC02 Competências técnicas ----

    private Parcial competencias(DadosCompatibilidade d) {
        if (d.pedidas() == null || d.pedidas().isEmpty()) {
            return Parcial.sem(CodigoCriterio.CC02, "a vaga não indica competências (é igual para todos os candidatos).");
        }
        List<CompetenciaPedida> pedidas = d.pedidas().stream()
                .sorted(Comparator.comparing(CompetenciaPedida::nome)).toList();
        List<String> obrigPossui = new ArrayList<>();
        List<String> obrigFaltam = new ArrayList<>();
        List<String> desejPossui = new ArrayList<>();
        List<String> desejFaltam = new ArrayList<>();
        List<AbaixoDoNivel> abaixo = new ArrayList<>();
        double pontos = 0;
        double maximo = 0;
        for (CompetenciaPedida pedida : pedidas) {
            int valor = pedida.obrigatoria() ? 2 : 1;
            maximo += valor;
            Short nivel = d.niveisEstudante().get(pedida.competenciaId());
            List<String> possui = pedida.obrigatoria() ? obrigPossui : desejPossui;
            List<String> faltam = pedida.obrigatoria() ? obrigFaltam : desejFaltam;
            if (nivel == null) {
                faltam.add(pedida.nome());
            } else if (nivel >= pedida.nivelMinimo()) {
                possui.add(pedida.nome());
                pontos += valor;
            } else {
                possui.add(pedida.nome());
                abaixo.add(new AbaixoDoNivel(pedida.nome(), pedida.nivelMinimo(), nivel));
                pontos += valor / 2.0;
            }
        }
        int totalObrig = obrigPossui.size() + obrigFaltam.size();
        int totalDesej = desejPossui.size() + desejFaltam.size();
        List<String> frases = new ArrayList<>();
        if (totalObrig > 0) {
            String frase = "Possui " + obrigPossui.size() + " de " + totalObrig + " competências obrigatórias.";
            if (obrigFaltam.size() == 1) {
                frase += " Falta: " + obrigFaltam.get(0) + " (obrigatória).";
            } else if (obrigFaltam.size() > 1) {
                frase += " Faltam: " + String.join(", ", obrigFaltam) + " (obrigatórias).";
            }
            frases.add(frase);
        }
        if (totalDesej > 0) {
            frases.add("Desejáveis: " + desejPossui.size() + " de " + totalDesej + ".");
        }
        DetalheCompetencias detalhe = new DetalheCompetencias(
                new GrupoCompetencias(totalObrig, obrigPossui, obrigFaltam),
                new GrupoCompetencias(totalDesej, desejPossui, desejFaltam), abaixo);
        return new Parcial(CodigoCriterio.CC02, true, (int) Math.round(pontos / maximo * 100),
                String.join(" ", frases), detalhe);
    }

    // ---- CC03 Nível académico ----

    private Parcial nivel(DadosCompatibilidade d, boolean e) {
        Short ano = d.anoEstudante();
        Short minimo = d.anoMinimo();
        if (minimo == null) {
            if (ano == null) {
                return Parcial.sem(CodigoCriterio.CC03, e ? "não indicou o seu ano e a vaga não pede um ano mínimo."
                        : "o estudante não indicou o ano e a vaga não pede um ano mínimo.");
            }
            return Parcial.com(CodigoCriterio.CC03, 100, "A vaga não pede um ano mínimo.");
        }
        if (ano == null) {
            return Parcial.sem(CodigoCriterio.CC03, e ? "não indicou o seu ano." : "o estudante não indicou o ano.");
        }
        return Parcial.com(CodigoCriterio.CC03, ano >= minimo ? 100 : 0, "A vaga pede o " + minimo
                + ".º ano ou superior; " + (e ? "está no " : "o estudante está no ") + ano + ".º.");
    }

    // ---- CC04 Interesses profissionais ----

    private Parcial interesses(DadosCompatibilidade d, boolean e) {
        Set<String> areas = d.areasInteresse();
        if (areas == null || areas.isEmpty()) {
            return Parcial.sem(CodigoCriterio.CC04, e ? "ainda não escolheu áreas." : "o estudante ainda não escolheu áreas.");
        }
        String area = d.areaFormacao();
        if (area != null && areas.stream().anyMatch(a -> normalizar(a).equals(normalizar(area)))) {
            return Parcial.com(CodigoCriterio.CC04, 100, "A área da vaga (" + area + ") está entre as que "
                    + (e ? "escolheu." : "o estudante escolheu."));
        }
        if (d.semelhancaInteresses() == null) {
            return Parcial.sem(CodigoCriterio.CC04, "ainda não há dados para comparar os interesses com a área da vaga.");
        }
        int p = reescalar(d.semelhancaInteresses());
        return Parcial.com(CodigoCriterio.CC04, p, "As áreas que " + (e ? "escolheu" : "o estudante escolheu") + " ("
                + String.join(", ", areas.stream().sorted().toList()) + ") comparadas com a área da vaga (" + area
                + "): " + p + " %.");
    }

    // ---- CC05 Localização e modalidade ----

    private Parcial localizacao(DadosCompatibilidade d, boolean e) {
        String modalidadeVaga = d.modalidadeVaga();
        boolean deslocacaoContou = false;
        Integer modalidade = null;
        if (d.disponibilidade() != null && modalidadeVaga != null) {
            String estudante = d.disponibilidade().name();
            if (estudante.equals(modalidadeVaga)) {
                modalidade = 100;
            } else if (estudante.equals("HIBRIDO") || modalidadeVaga.equals("HIBRIDO")) {
                modalidade = 50;
            } else if (d.aceitaDeslocar()) {
                modalidade = 50;
                deslocacaoContou = true;
            } else {
                modalidade = 0;
            }
        }
        Integer local = null;
        if ("REMOTO".equals(modalidadeVaga)) {
            local = 100;
        } else if (d.localizacaoEstudante() != null && d.localizacaoVaga() != null) {
            if (localizacoes.coincidem(d.localizacaoEstudante(), d.localizacaoVaga())) {
                local = 100;
            } else if (d.aceitaDeslocar()) {
                local = 50;
                deslocacaoContou = true;
            } else {
                local = 0;
            }
        }
        if (modalidade == null && local == null) {
            return Parcial.sem(CodigoCriterio.CC05, e ? "não indicou as suas preferências de trabalho."
                    : "o estudante não indicou preferências de trabalho.");
        }
        int valor = modalidade == null ? local : local == null ? modalidade
                : (int) Math.round((modalidade + local) / 2.0);
        StringBuilder texto = new StringBuilder(modalidadeDaVaga(modalidadeVaga));
        if (d.localizacaoVaga() != null && !"REMOTO".equals(modalidadeVaga)) {
            texto.append(" em ").append(d.localizacaoVaga());
        }
        if (d.disponibilidade() != null) {
            texto.append(e ? "; prefere " : "; o estudante prefere ").append(preferencia(d.disponibilidade()));
        }
        if (deslocacaoContou) {
            texto.append(", mas aceita deslocar-se");
        }
        return Parcial.com(CodigoCriterio.CC05, valor, texto.append(".").toString());
    }

    private static String modalidadeDaVaga(String modalidade) {
        if (modalidade == null) {
            return "Vaga";
        }
        return switch (modalidade) {
            case "PRESENCIAL" -> "Presencial";
            case "REMOTO" -> "Remota";
            case "HIBRIDO" -> "Híbrida";
            default -> modalidade;
        };
    }

    private static String preferencia(Disponibilidade d) {
        return switch (d) {
            case PRESENCIAL -> "Presencial";
            case REMOTO -> "Remoto";
            case HIBRIDO -> "Híbrido";
        };
    }

    // ---- S Semelhança semântica ----

    private SemanticaResponse semantica(DadosCompatibilidade d, Leitor leitor) {
        boolean e = leitor == Leitor.ESTUDANTE;
        List<String> tem = new ArrayList<>();
        List<String> falta = new ArrayList<>();
        String texto = normalizar(d.textoPerfil());
        if (d.pedidas() != null) {
            d.pedidas().stream().map(CompetenciaPedida::nome).distinct().sorted().forEach(nome ->
                    (contemPalavra(texto, normalizar(nome)) ? tem : falta).add(nome));
        }
        if (d.semelhanca() == null) {
            return new SemanticaResponse(false, null, null, e
                    ? "O seu perfil ainda não tem texto para comparar (resumo ou CV)."
                    : "O perfil do estudante ainda não tem texto para comparar.", tem, falta);
        }
        // Só o curso (dos dados académicos) não chega: S conta quando o estudante escreveu algo seu.
        boolean temTextoProprio = (d.textoPerfil() != null && !d.textoPerfil().isBlank())
                || (d.niveisEstudante() != null && !d.niveisEstudante().isEmpty());
        if (!temTextoProprio) {
            return new SemanticaResponse(false, null, null, e
                    ? "O seu perfil ainda não tem texto seu para comparar (resumo, CV ou competências)."
                    : "O perfil do estudante ainda não tem texto seu para comparar (resumo, CV ou competências).",
                    tem, falta);
        }
        int p = reescalar(d.semelhanca());
        String adjetivo = p >= 75 ? "muito semelhantes" : p >= 50 ? "semelhantes"
                : p >= 25 ? "pouco semelhantes" : "muito diferentes";
        return new SemanticaResponse(true, Math.round(d.semelhanca() * 100) / 100.0, p,
                (e ? "O seu perfil" : "O perfil do estudante") + " e a descrição da vaga são " + adjetivo + ".",
                tem, falta);
    }

    // ---- Sugestões (só para o estudante) ----

    private List<Sugestao> sugestoes(DadosCompatibilidade d, Double exato, SemanticaResponse semantica) {
        List<Sugestao> lista = new ArrayList<>();
        if (d.pedidas() != null) {
            d.pedidas().stream().sorted(Comparator.comparing(CompetenciaPedida::nome)).forEach(pedida -> {
                Short nivel = d.niveisEstudante().get(pedida.competenciaId());
                if (nivel != null && nivel >= pedida.nivelMinimo()) {
                    return;
                }
                Map<Long, Short> niveis = new HashMap<>(d.niveisEstudante());
                niveis.put(pedida.competenciaId(), (short) pedida.nivelMinimo());
                String texto = nivel == null
                        ? "Se tem " + pedida.nome() + ", acrescente-a às suas competências (nível "
                        + pedida.nivelMinimo() + " ou mais)."
                        : "Se já domina " + pedida.nome() + " ao nível " + pedida.nivelMinimo()
                        + ", atualize o nível nas suas competências.";
                lista.add(new Sugestao(texto + SO_SE_FOR_VERDADE, ganho(exato, comNiveis(d, niveis))));
            });
        }
        if ((d.areasInteresse() == null || d.areasInteresse().isEmpty()) && d.areaFormacao() != null) {
            lista.add(new Sugestao("Escolha no perfil as áreas que lhe interessam." + SO_SE_FOR_VERDADE,
                    ganho(exato, comAreas(d, Set.of(d.areaFormacao())))));
        }
        if (d.anoEstudante() == null && d.anoMinimo() == null) {
            lista.add(new Sugestao("Indique o seu ano no perfil." + SO_SE_FOR_VERDADE,
                    ganho(exato, comAno(d, (short) 5))));
        }
        if (d.cursoId() == null) {
            lista.add(new Sugestao("Indique o seu curso no perfil." + SO_SE_FOR_VERDADE, null));
        }
        if (!semantica.avaliada()) {
            lista.add(new Sugestao("Escreva o resumo ou envie o CV para comparar o seu perfil com a vaga."
                    + SO_SE_FOR_VERDADE, null));
        }
        if (!semantica.pistasFalta().isEmpty()) {
            lista.add(new Sugestao("A vaga fala de " + juntarComE(semantica.pistasFalta())
                    + " e o seu perfil não. Se tem experiência, conte-a no resumo ou no CV." + SO_SE_FOR_VERDADE,
                    null));
        }
        return lista.stream()
                .filter(s -> s.ganho() == null || s.ganho() > 0)
                .sorted(Comparator.comparing(Sugestao::ganho, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(3)
                .toList();
    }

    private Integer ganho(Double exato, DadosCompatibilidade simulado) {
        Double novo = score(simulado);
        return exato == null || novo == null ? null : (int) Math.round(novo - exato);
    }

    private static DadosCompatibilidade comNiveis(DadosCompatibilidade d, Map<Long, Short> niveis) {
        return new DadosCompatibilidade(d.semelhanca(), d.semelhancaCursoArea(), d.pedidas(), niveis, d.cursoId(),
                d.cursoNome(), d.cursosAlvo(), d.areaFormacao(), d.disponibilidade(), d.modalidadeVaga(),
                d.localizacaoEstudante(), d.localizacaoVaga(), d.aceitaDeslocar(), d.soCursosIndicados(),
                d.anoMinimo(), d.modalidadeExigida(), d.anoEstudante(), d.areasInteresse(),
                d.semelhancaInteresses(), d.textoPerfil());
    }

    private static DadosCompatibilidade comAreas(DadosCompatibilidade d, Set<String> areas) {
        return new DadosCompatibilidade(d.semelhanca(), d.semelhancaCursoArea(), d.pedidas(), d.niveisEstudante(),
                d.cursoId(), d.cursoNome(), d.cursosAlvo(), d.areaFormacao(), d.disponibilidade(), d.modalidadeVaga(),
                d.localizacaoEstudante(), d.localizacaoVaga(), d.aceitaDeslocar(), d.soCursosIndicados(),
                d.anoMinimo(), d.modalidadeExigida(), d.anoEstudante(), areas, d.semelhancaInteresses(),
                d.textoPerfil());
    }

    private static DadosCompatibilidade comAno(DadosCompatibilidade d, short ano) {
        return new DadosCompatibilidade(d.semelhanca(), d.semelhancaCursoArea(), d.pedidas(), d.niveisEstudante(),
                d.cursoId(), d.cursoNome(), d.cursosAlvo(), d.areaFormacao(), d.disponibilidade(), d.modalidadeVaga(),
                d.localizacaoEstudante(), d.localizacaoVaga(), d.aceitaDeslocar(), d.soCursosIndicados(),
                d.anoMinimo(), d.modalidadeExigida(), ano, d.areasInteresse(), d.semelhancaInteresses(),
                d.textoPerfil());
    }

    // ---- Auxiliares de texto ----

    /** Sem acentos, minúsculas, espaços simples. */
    static String normalizar(String s) {
        if (s == null) {
            return "";
        }
        String semAcentos = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return semAcentos.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
    }

    /** A palavra (ou expressão) aparece no texto, sem fazer parte de outra palavra. */
    private static boolean contemPalavra(String texto, String palavra) {
        if (palavra.isEmpty()) {
            return false;
        }
        return Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(palavra) + "(?![\\p{L}\\p{N}])")
                .matcher(texto).find();
    }

    private static String juntarComE(List<String> nomes) {
        if (nomes.size() == 1) {
            return nomes.get(0);
        }
        return String.join(", ", nomes.subList(0, nomes.size() - 1)) + " e " + nomes.get(nomes.size() - 1);
    }
}
