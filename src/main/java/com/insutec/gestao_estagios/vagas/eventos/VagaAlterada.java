package com.insutec.gestao_estagios.vagas.eventos;

import java.util.List;

/** Uma vaga publicada com candidaturas ativas teve alterações críticas confirmadas. resumo: o que mudou, já em texto. */
public record VagaAlterada(Long vagaId, List<String> resumo, Long autorId) {
}
