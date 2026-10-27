package com.insutec.gestao_estagios.competencias.service;

import com.insutec.gestao_estagios.competencias.entity.Competencia;
import com.insutec.gestao_estagios.competencias.repository.CompetenciaRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CompetenciaServiceTest {

    @Mock private CompetenciaRepository competenciaRepository;
    @InjectMocks private CompetenciaService competenciaService;

    @Test
    void obterOuCriarReutilizaCompetenciaExistente() {
        Competencia existente = new Competencia();
        existente.setNome("Spring Boot");
        existente.setNomeNormalizado("spring boot");
        when(competenciaRepository.findByNomeNormalizado("spring boot"))
                .thenReturn(Optional.of(existente));

        assertThat(competenciaService.obterOuCriar(" SPRING  boot")).isSameAs(existente);
        verify(competenciaRepository, never()).save(any());
    }

    @Test
    void obterOuCriarCriaCompetenciaNovaComONomeEscrito() {
        when(competenciaRepository.findByNomeNormalizado("docker")).thenReturn(Optional.empty());
        when(competenciaRepository.save(any(Competencia.class))).thenAnswer(inv -> inv.getArgument(0));

        Competencia nova = competenciaService.obterOuCriar("  Docker ");

        assertThat(nova.getNome()).isEqualTo("Docker");
        assertThat(nova.getNomeNormalizado()).isEqualTo("docker");
    }
}
