package com.insutec.gestao_estagios.identity.service;

import com.insutec.gestao_estagios.identity.repository.PapelRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class PapelServiceTest {

    @Mock private PapelRepository papelRepository;
    @InjectMocks private PapelService papelService;

    @Test
    void nomeNuloDaMensagemEmVezDeNullPointer() {
        assertThatThrownBy(() -> papelService.buscarPapelPeloNome(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("O papel é obrigatório");
    }

    @Test
    void filtroNuloDaMensagemEmVezDeNullPointer() {
        assertThatThrownBy(() -> papelService.filtrarPorNome(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("O papel é obrigatório");
    }
}
