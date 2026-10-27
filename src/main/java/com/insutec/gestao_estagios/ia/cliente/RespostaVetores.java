package com.insutec.gestao_estagios.ia.cliente;

import java.util.List;

public record RespostaVetores(String modelo, int dimensao, List<float[]> vetores) {
}
