package com.insutec.gestao_estagios.ia.cliente;

import java.util.List;

/**
 * Texto de um PDF enviado como CV e se parece mesmo um CV (só um CV conta na compatibilidade).
 *
 * @param pareceCv o serviço de IA achou que é um CV (sentido + sinais); null num serviço antigo
 * @param margem   semelhança aos exemplos de CV menos aos de outros documentos; null se ilegível
 * @param sinais   marcas de CV encontradas (secções, email, telefone)
 */
public record RespostaCv(String texto, int paginas, boolean legivel, Boolean pareceCv, Double margem,
                         List<String> sinais) {
}
