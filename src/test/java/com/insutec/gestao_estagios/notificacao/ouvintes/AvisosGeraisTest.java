package com.insutec.gestao_estagios.notificacao.ouvintes;

import com.insutec.gestao_estagios.documentos.entity.DocumentoEstudante;
import com.insutec.gestao_estagios.documentos.entity.TipoDocumento;
import com.insutec.gestao_estagios.documentos.eventos.DocumentosAvaliados;
import com.insutec.gestao_estagios.documentos.repository.DocumentoEstudanteRepository;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.eventos.EmpresaRegistada;
import com.insutec.gestao_estagios.empresas.repository.EmpresaRepository;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.externos.entity.EstadoPedidoExterno;
import com.insutec.gestao_estagios.externos.entity.PedidoEstagioExterno;
import com.insutec.gestao_estagios.externos.eventos.PedidoExternoMudou;
import com.insutec.gestao_estagios.externos.repository.PedidoEstagioExternoRepository;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.notificacao.service.Aviso;
import com.insutec.gestao_estagios.notificacao.service.NotificacaoService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estudante;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AvisosGeraisTest {

    private final DocumentoEstudanteRepository documentos = mock(DocumentoEstudanteRepository.class);
    private final EmpresaRepository empresas = mock(EmpresaRepository.class);
    private final PedidoEstagioExternoRepository pedidos = mock(PedidoEstagioExternoRepository.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final NotificacaoService notificacoes = mock(NotificacaoService.class);
    private final AvisosGerais ouvinte = new AvisosGerais(mock(PlatformTransactionManager.class), documentos, empresas,
            pedidos, usuarios, notificacoes);

    private List<Aviso> capturados(Long autor) {
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Aviso>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificacoes).notificar(captor.capture(), eq(autor));
        return captor.getValue();
    }

    private static DocumentoEstudante doc(long id, Estudante dono, String motivo) {
        TipoDocumento tipo = new TipoDocumento();
        tipo.setNome("Declaração de frequência");
        DocumentoEstudante d = new DocumentoEstudante();
        d.setId(id);
        d.setEstudante(dono);
        d.setTipoDocumento(tipo);
        d.setMotivoRejeicao(motivo);
        return d;
    }

    @Test
    void loteDeVariosEstudantesUmAvisoPorEstudante() {
        Estudante ana = estudante(10);
        Estudante rui = estudante(11);
        when(documentos.findAllById(List.of(1L, 2L, 3L, 4L, 5L))).thenReturn(List.of(
                doc(1, ana, null), doc(2, ana, null), doc(3, ana, null), doc(4, rui, null), doc(5, rui, null)));

        ouvinte.aoAvaliarDocumentos(new DocumentosAvaliados(List.of(1L, 2L, 3L, 4L, 5L), true, 60L));

        List<Aviso> a = capturados(60L);
        assertThat(a).extracting(Aviso::destinatarioId).containsExactly(10L, 11L);
        assertThat(a).extracting(Aviso::tipo).containsOnly(TipoNotificacao.DOCUMENTO_VALIDADO);
        assertThat(a).extracting(Aviso::mensagem).containsExactly("3 documento(s) validado(s).",
                "2 documento(s) validado(s).");
        assertThat(a.getFirst().link()).isEqualTo("/estudante/documentos");
    }

    @Test
    void documentoRejeitadoLevaOMotivo() {
        when(documentos.findAllById(List.of(1L))).thenReturn(List.of(doc(1, estudante(10), "Ilegível.")));

        ouvinte.aoAvaliarDocumentos(new DocumentosAvaliados(List.of(1L), false, 60L));

        assertThat(capturados(60L)).singleElement().satisfies(x -> {
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.DOCUMENTO_REJEITADO);
            assertThat(x.mensagem()).isEqualTo("«Declaração de frequência» foi rejeitado: Ilegível.");
            assertThat(x.email()).isTrue();
            assertThat(x.referencia()).isEqualTo("documento:1");
        });
    }

    @Test
    void empresaRegistadaAvisaOsAdministradores() {
        Empresa e = new Empresa();
        e.setId(3L);
        e.setNome("Empresa X");
        when(empresas.findById(3L)).thenReturn(Optional.of(e));
        when(usuarios.findByPapeis_NomeAndContaAtivaTrue("ADMIN")).thenReturn(List.of(usuario(1, "admin@x.ao", "ADMIN")));

        ouvinte.aoRegistarEmpresa(new EmpresaRegistada(3L));

        assertThat(capturados(null)).singleElement().satisfies(x -> {
            assertThat(x.destinatarioId()).isEqualTo(1L);
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.EMPRESA_REGISTADA);
            assertThat(x.mensagem()).isEqualTo("Empresa X pediu registo e aguarda aprovação.");
            assertThat(x.link()).isEqualTo("/inicio");
        });
    }

    private PedidoEstagioExterno pedido(EstadoPedidoExterno estado, String motivo) {
        Estudante ana = estudante(10);
        ana.getUsuario().setNomeCompleto("Ana Silva");
        PedidoEstagioExterno p = new PedidoEstagioExterno();
        p.setId(4L);
        p.setEstudante(ana);
        p.setEmpresaNome("Loja do Tio");
        p.setEstado(estado);
        p.setMotivoRejeicao(motivo);
        when(pedidos.findById(4L)).thenReturn(Optional.of(p));
        return p;
    }

    @Test
    void pedidoExternoNovoAvisaACoordenacao() {
        pedido(EstadoPedidoExterno.PENDENTE, null);
        when(usuarios.findByInstituicao_IdAndPapeis_NomeAndContaAtivaTrue(1L, "INSTITUICAO"))
                .thenReturn(List.of(usuario(60, "c@x.ao", "INSTITUICAO")));

        ouvinte.aoMudarPedidoExterno(new PedidoExternoMudou(4L, 10L));

        assertThat(capturados(10L)).singleElement().satisfies(x -> {
            assertThat(x.destinatarioId()).isEqualTo(60L);
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.EXTERNO_PEDIDO);
            assertThat(x.mensagem()).isEqualTo("Ana Silva pediu aprovação de um estágio na Loja do Tio.");
            assertThat(x.link()).isEqualTo("/coordenacao/estagios-externos");
        });
    }

    @Test
    void aprovarConcluidoAvisaOOrientador() {
        PedidoEstagioExterno p = pedido(EstadoPedidoExterno.APROVADO, null);
        p.setConcluido(true);
        var estagio = com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioExterno(50);
        estagio.setOrientador(com.insutec.gestao_estagios.estagios.CenarioEstagio.orientador(30,
                com.insutec.gestao_estagios.estagios.CenarioEstagio.INSUTEC));
        p.setEstagio(estagio);

        ouvinte.aoMudarPedidoExterno(new PedidoExternoMudou(4L, 60L));

        assertThat(capturados(60L)).hasSize(2).anySatisfy(x -> {
            assertThat(x.destinatarioId()).isEqualTo(30L);
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.EXTERNO_PARA_AVALIAR);
            assertThat(x.titulo()).isEqualTo("Relatório para avaliar");
            assertThat(x.mensagem()).isEqualTo("Tem um relatório de estágio externo para avaliar: Ana Silva (Loja do Tio).");
            assertThat(x.link()).isEqualTo("/orientador/estagios/50");
        });
    }

    @Test
    void pedidoExternoAprovadoERejeitado() {
        pedido(EstadoPedidoExterno.APROVADO, null);
        ouvinte.aoMudarPedidoExterno(new PedidoExternoMudou(4L, 60L));
        assertThat(capturados(60L)).singleElement().satisfies(x -> {
            assertThat(x.destinatarioId()).isEqualTo(10L);
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.EXTERNO_RESPONDIDO);
            assertThat(x.titulo()).isEqualTo("Estágio externo aprovado");
            assertThat(x.mensagem()).isEqualTo("O seu pedido de estágio na Loja do Tio foi aprovado.");
            assertThat(x.link()).isEqualTo("/estudante/estagio-externo");
        });

        reset(notificacoes);
        pedido(EstadoPedidoExterno.REJEITADO, "Sem carimbo.");
        ouvinte.aoMudarPedidoExterno(new PedidoExternoMudou(4L, 60L));
        assertThat(capturados(60L).getFirst().mensagem())
                .isEqualTo("O seu pedido de estágio na Loja do Tio foi rejeitado: Sem carimbo.");
    }

    @Test
    void pedidoCanceladoIgnorado() {
        pedido(EstadoPedidoExterno.CANCELADO, null);

        ouvinte.aoMudarPedidoExterno(new PedidoExternoMudou(4L, 10L));

        verify(notificacoes, never()).notificar(anyList(), any());
    }

    @Test
    void ouvinteEngoleErros() {
        when(empresas.findById(3L)).thenThrow(new IllegalStateException("x"));

        assertThatCode(() -> ouvinte.aoRegistarEmpresa(new EmpresaRegistada(3L))).doesNotThrowAnyException();
    }
}
