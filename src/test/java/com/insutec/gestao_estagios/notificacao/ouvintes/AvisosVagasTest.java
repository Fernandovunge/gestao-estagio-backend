package com.insutec.gestao_estagios.notificacao.ouvintes;

import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.notificacao.service.Aviso;
import com.insutec.gestao_estagios.notificacao.service.NotificacaoService;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import com.insutec.gestao_estagios.vagas.eventos.VagaAlterada;
import com.insutec.gestao_estagios.vagas.repository.VagaRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AvisosVagasTest {

    private final VagaRepository vagas = mock(VagaRepository.class);
    private final CandidaturaRepository candidaturas = mock(CandidaturaRepository.class);
    private final NotificacaoService notificacoes = mock(NotificacaoService.class);
    private final AvisosVagas ouvinte = new AvisosVagas(mock(PlatformTransactionManager.class), vagas, candidaturas, notificacoes);

    private Candidatura candidatura(Vaga vaga, long usuarioId, String numero) {
        Estudante e = new Estudante(usuario(usuarioId, numero + "@x.ao", "ESTUDANTE"), numero);
        Candidatura c = Candidatura.nova(vaga, e, null, e.getUsuario());
        ReflectionTestUtils.setField(c, "id", usuarioId);
        return c;
    }

    @Test
    void avisaOsAtivosComOResumo() {
        Empresa empresa = new Empresa();
        empresa.setNome("Tech Angola");
        Vaga vaga = new Vaga();
        vaga.setId(5L);
        vaga.setTitulo("Backend Java");
        vaga.setEmpresa(empresa);
        when(vagas.findById(5L)).thenReturn(Optional.of(vaga));
        when(candidaturas.findByVaga_IdAndEstadoIn(eq(5L), eq(List.of(EstadoCandidatura.SUBMETIDA, EstadoCandidatura.EM_ENTREVISTA, EstadoCandidatura.APROVADA))))
                .thenReturn(List.of(candidatura(vaga, 11, "INF11"), candidatura(vaga, 12, "INF12")));

        ouvinte.aoAlterar(new VagaAlterada(5L, List.of("modalidade (Remoto → Presencial)", "título"), 30L));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Aviso>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificacoes).notificar(captor.capture(), eq(30L));
        assertThat(captor.getValue()).extracting(Aviso::destinatarioId).containsExactly(11L, 12L);
        assertThat(captor.getValue().get(0)).satisfies(a -> {
            assertThat(a.tipo()).isEqualTo(TipoNotificacao.VAGA_ALTERADA);
            assertThat(a.titulo()).isEqualTo("Vaga alterada");
            assertThat(a.mensagem()).isEqualTo("A vaga «Backend Java» da Tech Angola foi alterada: modalidade (Remoto → Presencial), título.");
            assertThat(a.link()).isEqualTo("/estudante/candidaturas");
            assertThat(a.referencia()).isEqualTo("vaga:5");
            assertThat(a.email()).isTrue();
        });
    }
}
