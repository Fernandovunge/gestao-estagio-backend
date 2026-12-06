package com.insutec.gestao_estagios.cartas.dto;

import java.util.List;

/** {@code campos}: os campos que o texto pode usar, já com as chavetas ("{curso}"). */
public record CartaConfiguracaoResponse(String texto, List<String> campos, boolean temCarimbo, boolean temLogotipo) {
}
