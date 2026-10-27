package com.insutec.gestao_estagios.ia.servico;

import com.insutec.gestao_estagios.ia.IaProperties;
import com.insutec.gestao_estagios.ia.cliente.ClienteIa;
import com.insutec.gestao_estagios.ia.cliente.RespostaSaude;
import com.insutec.gestao_estagios.ia.dto.EstadoIaResponse;
import com.insutec.gestao_estagios.ia.dto.RecalculoResponse;
import com.insutec.gestao_estagios.ia.vetores.EstadoVetor;
import com.insutec.gestao_estagios.ia.vetores.RepositorioVetores;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/** Estado da IA e recálculo de todos os vetores (administração). */
@Service
public class EstadoIaService {

    private final IaProperties propriedades;
    private final ClienteIa cliente;
    private final RepositorioVetores vetores;

    public EstadoIaService(IaProperties propriedades, ClienteIa cliente, RepositorioVetores vetores) {
        this.propriedades = propriedades;
        this.cliente = cliente;
        this.vetores = vetores;
    }

    public EstadoIaResponse estado() {
        Map<EstadoVetor, Long> contagens = new EnumMap<>(EstadoVetor.class);
        for (EstadoVetor e : EstadoVetor.values()) {
            contagens.put(e, 0L);
        }
        contagens.putAll(vetores.contagens());

        if (!propriedades.ligada()) {
            return new EstadoIaResponse(false, "DESLIGADO", propriedades.getModelo(), contagens);
        }
        Optional<RespostaSaude> saude = cliente.saude();
        return new EstadoIaResponse(true, saude.isPresent() ? "DISPONIVEL" : "INDISPONIVEL",
                saude.map(RespostaSaude::modelo).orElse(propriedades.getModelo()), contagens);
    }

    @Transactional
    public RecalculoResponse recalcular() {
        return new RecalculoResponse(vetores.marcarTodosPendentes());
    }
}
