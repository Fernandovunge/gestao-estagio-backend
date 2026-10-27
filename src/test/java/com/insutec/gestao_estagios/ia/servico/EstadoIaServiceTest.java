package com.insutec.gestao_estagios.ia.servico;

import com.insutec.gestao_estagios.ia.IaProperties;
import com.insutec.gestao_estagios.ia.cliente.ClienteIa;
import com.insutec.gestao_estagios.ia.cliente.RespostaSaude;
import com.insutec.gestao_estagios.ia.dto.EstadoIaResponse;
import com.insutec.gestao_estagios.ia.vetores.EstadoVetor;
import com.insutec.gestao_estagios.ia.vetores.RepositorioVetores;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EstadoIaServiceTest {

    private final IaProperties propriedades = new IaProperties();
    private final ClienteIa cliente = mock(ClienteIa.class);
    private final RepositorioVetores vetores = mock(RepositorioVetores.class);
    private final EstadoIaService servico = new EstadoIaService(propriedades, cliente, vetores);

    @Test
    void desligada() {
        propriedades.setChave("");
        when(vetores.contagens()).thenReturn(Map.of());
        EstadoIaResponse r = servico.estado();
        assertThat(r.ligada()).isFalse();
        assertThat(r.servico()).isEqualTo("DESLIGADO");
        assertThat(r.modelo()).isEqualTo(propriedades.getModelo());
        verify(cliente, never()).saude();
    }

    @Test
    void ligadaEDisponivel() {
        propriedades.setChave("x");
        when(cliente.saude()).thenReturn(Optional.of(new RespostaSaude("ok", "modelo-do-python", 384, "cuda")));
        when(vetores.contagens()).thenReturn(Map.of(EstadoVetor.ATUALIZADO, 120L, EstadoVetor.PENDENTE, 3L));
        EstadoIaResponse r = servico.estado();
        assertThat(r.ligada()).isTrue();
        assertThat(r.servico()).isEqualTo("DISPONIVEL");
        assertThat(r.modelo()).isEqualTo("modelo-do-python");
        assertThat(r.vetores()).containsEntry(EstadoVetor.ATUALIZADO, 120L)
                .containsEntry(EstadoVetor.PENDENTE, 3L)
                .containsEntry(EstadoVetor.SEM_TEXTO, 0L)
                .containsEntry(EstadoVetor.ERRO, 0L)
                .hasSize(4);
    }

    @Test
    void ligadaEIndisponivel() {
        propriedades.setChave("x");
        when(cliente.saude()).thenReturn(Optional.empty());
        when(vetores.contagens()).thenReturn(Map.of());
        EstadoIaResponse r = servico.estado();
        assertThat(r.servico()).isEqualTo("INDISPONIVEL");
        assertThat(r.modelo()).isEqualTo(propriedades.getModelo());
    }

    @Test
    void recalcularDevolveMarcados() {
        when(vetores.marcarTodosPendentes()).thenReturn(245);
        assertThat(servico.recalcular().marcados()).isEqualTo(245);
    }
}
