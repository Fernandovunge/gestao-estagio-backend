package com.insutec.gestao_estagios.ia.recomendacoes;

import com.insutec.gestao_estagios.ia.compatibilidade.dto.CompatibilidadeResponse;
import com.insutec.gestao_estagios.vagas.dto.VagaResponse;

public record VagaRecomendada(VagaResponse vaga, CompatibilidadeResponse compatibilidade) {
}
