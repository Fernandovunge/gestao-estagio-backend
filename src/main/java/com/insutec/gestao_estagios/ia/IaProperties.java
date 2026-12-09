package com.insutec.gestao_estagios.ia;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Ligação ao serviço Python e regras da compatibilidade (spec da Fase 3, §3). */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.ia")
public class IaProperties {
    private String url = "http://127.0.0.1:8001";
    /** Chave partilhada com o serviço Python. Vazia = IA desligada. */
    private String chave = "";
    private String modelo = "paraphrase-multilingual-MiniLM-L12-v2";
    private int timeoutSegundos = 30;
    private long intervaloMs = 10_000;
    private int lote = 20;
    private int maxTentativas = 5;
    /** Quantas vagas o pgvector escolhe antes da pontuação completa. */
    private int candidatosRecomendacao = 100;
    /** Semelhança (cosseno) que vale 0 % e a que vale 100 %. */
    private double semelhancaMinima = 0.30;
    private double semelhancaMaxima = 0.85;
    /** Pesos dos critérios CC01–CC05 (monografia, Tabela 8). */
    private Criterios criterios = new Criterios();
    /** Score = α × P + (1 − α) × S (monografia, 2.5.2). */
    private double alfa = 0.6;
    /** Partes da localização que não contam na comparação (ex.: o país). */
    private List<String> localizacaoIgnorar = new ArrayList<>(List.of("angola"));

    public boolean ligada() {
        return chave != null && !chave.isBlank();
    }

    @Getter
    @Setter
    public static class Criterios {
        private int area = 25;
        private int competencias = 30;
        private int nivel = 20;
        private int interesses = 15;
        private int localizacao = 10;
    }
}
