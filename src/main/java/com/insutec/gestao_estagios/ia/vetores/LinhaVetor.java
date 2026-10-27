package com.insutec.gestao_estagios.ia.vetores;

/** Uma linha de vetor_ia, sem o vetor. */
public record LinhaVetor(TipoVetor tipo, long entidadeId, EstadoVetor estado, String modelo,
                         String hashTexto, int tentativas, boolean temVetor) {
}
