package com.insutec.gestao_estagios.avaliacao;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Regras da avaliação segundo o regulamento do INSUTEC (spec da Fase 5). */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.avaliacao")
public class AvaliacaoProperties {
    /** Mínimo de horas de estágio (regulamento: 80 h). */
    private int horasMinimas = 80;
    /** Dias depois do fim do estágio para o supervisor submeter a ficha. */
    private int prazoFichaDias = 7;
    /** Dias depois do fim do estágio para o estudante entregar o relatório final. */
    private int prazoRelatorioDias = 15;
    /** O regulamento não o prevê: desligado por omissão (D10). */
    private boolean relatorioIntercalar = false;
    private int notaAprovacao = 10;
    /** Percentagens mínimas para sugerir 5, 4, 3 e 2 (abaixo do último: 1). */
    private List<Integer> escaloesSugestao = new ArrayList<>(List.of(95, 85, 75, 60));
    /** Pesos dos critérios A–H (D12: iguais por omissão). */
    private Map<String, Integer> pesos = new LinkedHashMap<>(Map.of(
            "A", 1, "B", 1, "C", 1, "D", 1, "E", 1, "F", 1, "G", 1, "H", 1));
}
