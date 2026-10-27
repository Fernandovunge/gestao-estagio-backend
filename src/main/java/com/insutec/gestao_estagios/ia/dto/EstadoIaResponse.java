package com.insutec.gestao_estagios.ia.dto;

import com.insutec.gestao_estagios.ia.vetores.EstadoVetor;

import java.util.Map;

/**
 * @param servico DISPONIVEL, INDISPONIVEL (não responde) ou DESLIGADO (sem chave configurada)
 * @param vetores quantos vetores há em cada estado
 */
public record EstadoIaResponse(boolean ligada, String servico, String modelo, Map<EstadoVetor, Long> vetores) {
}
