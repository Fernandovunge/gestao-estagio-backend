package com.insutec.gestao_estagios.ia.compatibilidade;

import com.insutec.gestao_estagios.estudantes.entity.Disponibilidade;
import com.insutec.gestao_estagios.ia.IaProperties;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.AbaixoDoNivel;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.ChaveComponente;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.CompatibilidadeResponse;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.ComponenteResponse;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.DetalheCompetencias;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.EstadoCompatibilidade;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.GrupoCompetencias;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Compõe a compatibilidade a partir de dados já carregados (spec da Fase 3, §5). Sem acesso à base. */
@Component
public class CalculadoraCompatibilidade {

    private final IaProperties propriedades;
    private final ComparadorLocalizacao localizacoes;

    public CalculadoraCompatibilidade(IaProperties propriedades) {
        this.propriedades = propriedades;
        this.localizacoes = new ComparadorLocalizacao(propriedades.getLocalizacaoIgnorar());
    }

    public CompatibilidadeResponse calcular(DadosCompatibilidade d, Leitor leitor) {
        IaProperties.Pesos pesos = propriedades.getPesos();
        List<ComponenteResponse> componentes = List.of(
                semantica(d, leitor, pesos.getSemantica()),
                competencias(d, pesos.getCompetencias()),
                academico(d, pesos.getAcademico()),
                preferencias(d, leitor, pesos.getPreferencias()));

        double soma = 0;
        int somaPesos = 0;
        for (ComponenteResponse c : componentes) {
            if (c.avaliado()) {
                soma += (double) c.peso() * c.percentagem();
                somaPesos += c.peso();
            }
        }
        Double exato = somaPesos == 0 ? null : soma / somaPesos;
        Integer total = exato == null ? null : (int) Math.round(exato);
        return new CompatibilidadeResponse(EstadoCompatibilidade.CALCULADA, total, componentes, Instant.now(), exato);
    }

    /** Cosseno → percentagem: semelhancaMinima vale 0 %, semelhancaMaxima vale 100 %. */
    int reescalar(double cosseno) {
        double min = propriedades.getSemelhancaMinima();
        double max = propriedades.getSemelhancaMaxima();
        double fracao = Math.clamp((cosseno - min) / (max - min), 0.0, 1.0);
        return (int) Math.round(fracao * 100);
    }

    // ---- Semântica ----

    private ComponenteResponse semantica(DadosCompatibilidade d, Leitor leitor, int peso) {
        String nome = "Semelhança semântica";
        if (d.semelhanca() == null) {
            return naoAvaliado(ChaveComponente.SEMANTICA, nome, peso, "Perfil sem dados suficientes para comparar.");
        }
        int p = reescalar(d.semelhanca());
        String adjetivo = p >= 75 ? "muito semelhantes" : p >= 50 ? "semelhantes"
                : p >= 25 ? "pouco semelhantes" : "muito diferentes";
        String sujeito = leitor == Leitor.ESTUDANTE ? "O teu perfil" : "O perfil do estudante";
        return avaliado(ChaveComponente.SEMANTICA, nome, peso, p,
                sujeito + " e a descrição da vaga são " + adjetivo + ".", null);
    }

    // ---- Competências ----

    private ComponenteResponse competencias(DadosCompatibilidade d, int peso) {
        String nome = "Competências";
        if (d.pedidas() == null || d.pedidas().isEmpty()) {
            return naoAvaliado(ChaveComponente.COMPETENCIAS, nome, peso, "A vaga não indica competências.");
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
            if (!obrigFaltam.isEmpty()) {
                frase += " Falta: " + String.join(", ", obrigFaltam) + ".";
            }
            frases.add(frase);
        }
        if (totalDesej > 0) {
            frases.add("Desejáveis: " + desejPossui.size() + " de " + totalDesej + ".");
        }

        DetalheCompetencias detalhe = new DetalheCompetencias(
                new GrupoCompetencias(totalObrig, obrigPossui, obrigFaltam),
                new GrupoCompetencias(totalDesej, desejPossui, desejFaltam),
                abaixo);
        int percentagem = (int) Math.round(pontos / maximo * 100);
        return avaliado(ChaveComponente.COMPETENCIAS, nome, peso, percentagem, String.join(" ", frases), detalhe);
    }

    // ---- Académico ----

    private ComponenteResponse academico(DadosCompatibilidade d, int peso) {
        String nome = "Alinhamento académico";
        if (d.cursoId() == null) {
            return avaliado(ChaveComponente.ACADEMICO, nome, peso, 0, "Curso não indicado no perfil.", null);
        }
        if (d.cursosAlvo() != null && d.cursosAlvo().contains(d.cursoId())) {
            return avaliado(ChaveComponente.ACADEMICO, nome, peso, 100,
                    "O curso " + d.cursoNome() + " está entre os cursos indicados pela empresa.", null);
        }
        if (d.semelhancaCursoArea() == null) {
            return naoAvaliado(ChaveComponente.ACADEMICO, nome, peso, "A comparar o curso com a área da vaga.");
        }
        int p = reescalar(d.semelhancaCursoArea());
        return avaliado(ChaveComponente.ACADEMICO, nome, peso, p,
                "Curso " + d.cursoNome() + " comparado com a área " + d.areaFormacao() + ": " + p + "%.", null);
    }

    // ---- Preferências ----

    private ComponenteResponse preferencias(DadosCompatibilidade d, Leitor leitor, int peso) {
        String nome = "Preferências de trabalho";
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

        Integer localizacao = null;
        if ("REMOTO".equals(modalidadeVaga)) {
            localizacao = 100;
        } else if (d.localizacaoEstudante() != null && d.localizacaoVaga() != null) {
            if (localizacoes.coincidem(d.localizacaoEstudante(), d.localizacaoVaga())) {
                localizacao = 100;
            } else if (d.aceitaDeslocar()) {
                localizacao = 50;
                deslocacaoContou = true;
            } else {
                localizacao = 0;
            }
        }

        if (modalidade == null && localizacao == null) {
            return naoAvaliado(ChaveComponente.PREFERENCIAS, nome, peso, "Preferências de trabalho não indicadas.");
        }
        int percentagem = modalidade == null ? localizacao
                : localizacao == null ? modalidade
                : (int) Math.round((modalidade + localizacao) / 2.0);
        return avaliado(ChaveComponente.PREFERENCIAS, nome, peso, percentagem,
                explicacaoPreferencias(d, leitor, deslocacaoContou), null);
    }

    private static String explicacaoPreferencias(DadosCompatibilidade d, Leitor leitor, boolean deslocacaoContou) {
        StringBuilder texto = new StringBuilder(modalidadeDaVaga(d.modalidadeVaga()));
        if (d.localizacaoVaga() != null && !"REMOTO".equals(d.modalidadeVaga())) {
            texto.append(" em ").append(d.localizacaoVaga());
        }
        if (d.disponibilidade() != null) {
            texto.append(leitor == Leitor.ESTUDANTE ? "; preferes " : "; o estudante prefere ")
                    .append(preferencia(d.disponibilidade()));
        }
        if (deslocacaoContou) {
            texto.append(leitor == Leitor.ESTUDANTE ? ", mas aceitas deslocar-te" : ", mas aceita deslocar-se");
        }
        return texto.append(".").toString();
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

    // ---- Auxiliares ----

    private static ComponenteResponse avaliado(ChaveComponente chave, String nome, int peso, int percentagem,
                                               String explicacao, DetalheCompetencias detalhe) {
        return new ComponenteResponse(chave, nome, peso, true, percentagem, explicacao, detalhe);
    }

    private static ComponenteResponse naoAvaliado(ChaveComponente chave, String nome, int peso, String explicacao) {
        return new ComponenteResponse(chave, nome, peso, false, null, explicacao, null);
    }
}
