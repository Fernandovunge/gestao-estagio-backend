package com.insutec.gestao_estagios.avaliacao.service;

import com.insutec.gestao_estagios.avaliacao.entity.Avaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.TipoRelatorio;
import com.insutec.gestao_estagios.avaliacao.repository.RelatorioEstagioRepository;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;

/** Enquanto o relatório estiver devolvido, a ficha e a classificação esperam pela nova versão (spec 2026-11-21). */
final class DevolucaoRelatorio {

    static final String MENSAGEM = "O relatório foi devolvido; aguarde a nova versão.";

    private DevolucaoRelatorio() {
    }

    static void exigirNaoDevolvido(Avaliacao a, RelatorioEstagioRepository relatorios) {
        if (!a.getEstagio().isSemAcompanhamento()) {
            return;
        }
        boolean devolvido = relatorios.findByAvaliacao_IdAndTipo(a.getId(), TipoRelatorio.FINAL)
                .map(r -> r.getDevolvidoEm() != null).orElse(false);
        if (devolvido) {
            throw new RegraNegocioException(MENSAGEM);
        }
    }
}
