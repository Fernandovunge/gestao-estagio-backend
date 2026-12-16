package com.insutec.gestao_estagios.ia.vetores;

import java.util.Set;

/** Os vetores destes estudantes ficaram calculados: a compatibilidade deles pode ter mudado. */
public record CompatibilidadeRecalculada(Set<Long> estudantes) {
}
