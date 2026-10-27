package com.insutec.gestao_estagios.ia.recomendacoes;

import java.util.List;

public record RecomendacoesResponse(EstadoRecomendacoes estado, List<VagaRecomendada> itens,
                                    int pagina, int tamanho, long total) {
}
