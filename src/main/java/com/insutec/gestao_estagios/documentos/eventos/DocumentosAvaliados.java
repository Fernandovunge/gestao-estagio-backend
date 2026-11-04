package com.insutec.gestao_estagios.documentos.eventos;

import java.util.List;

/** Documentos validados em lote (validados = true) ou um documento rejeitado. */
public record DocumentosAvaliados(List<Long> documentoIds, boolean validados, Long autorId) {
}
