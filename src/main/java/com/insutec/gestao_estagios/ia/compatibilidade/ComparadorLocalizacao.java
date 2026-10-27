package com.insutec.gestao_estagios.ia.compatibilidade;

import com.insutec.gestao_estagios.competencias.NormalizadorCompetencia;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Compara localizações por partes separadas por vírgulas ("Luanda" coincide com "Talatona, Luanda"). */
public class ComparadorLocalizacao {

    private final Set<String> ignorar;

    public ComparadorLocalizacao(List<String> ignorar) {
        this.ignorar = ignorar.stream().map(NormalizadorCompetencia::chave).collect(Collectors.toSet());
    }

    public boolean coincidem(String a, String b) {
        return !Collections.disjoint(partes(a), partes(b)) && !partes(a).isEmpty();
    }

    private Set<String> partes(String localizacao) {
        if (localizacao == null) {
            return Set.of();
        }
        return Arrays.stream(localizacao.split(","))
                .filter(p -> !p.isBlank())
                .map(NormalizadorCompetencia::chave)
                .filter(p -> !ignorar.contains(p))
                .collect(Collectors.toSet());
    }
}
