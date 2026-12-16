package com.insutec.gestao_estagios.ia.recomendacoes;

import java.util.List;

/** aAtualizar: o perfil mudou há pouco e a compatibilidade nova chega dentro de instantes (evento "compatibilidade"). */
public record RecomendacoesResponse(EstadoRecomendacoes estado, List<VagaRecomendada> itens,
                                    int pagina, int tamanho, long total,
                                    boolean aAtualizar) {
}
