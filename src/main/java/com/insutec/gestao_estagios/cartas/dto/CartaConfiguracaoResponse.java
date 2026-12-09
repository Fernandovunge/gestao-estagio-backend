package com.insutec.gestao_estagios.cartas.dto;

import java.util.List;

/**
 * {@code campos}: os campos que o texto pode usar, já com as chavetas ("{curso}"). {@code textoInicial}: o do modelo, para repor.
 * {@code instituicao}: "nome (sigla)", o que o cabeçalho mostra sem logótipo e o que o campo {instituicao} vale.
 */
public record CartaConfiguracaoResponse(String texto, List<String> campos, boolean temCarimbo, boolean temLogotipo,
                                        String textoInicial, String instituicao) {
}
