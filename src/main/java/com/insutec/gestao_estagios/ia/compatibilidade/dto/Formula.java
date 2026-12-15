package com.insutec.gestao_estagios.ia.compatibilidade.dto;

/**
 * As contas da compatibilidade: P = Σ wᵢ × Cᵢ (pesos dos critérios avaliados reescalados para 100),
 * S = semelhança semântica (0–100) e Score = α × P + (1 − α) × S. Valores sem arredondar.
 */
public record Formula(double alfa, Double p, Double s, Double score) {
}
